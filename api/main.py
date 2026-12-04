from fastapi import FastAPI, Depends, HTTPException, status
from fastapi.middleware.cors import CORSMiddleware
from fastapi.security import OAuth2PasswordBearer
from fastapi.exceptions import RequestValidationError, ResponseValidationError
from fastapi.responses import JSONResponse
from sqlalchemy import select, update, func, case
from sqlalchemy.ext.asyncio import AsyncSession
from datetime import datetime, timezone, timedelta
from decimal import Decimal
import uuid

from database import engine, get_db, Base
from models import Usuario, Tarjeta, Transaccion, AppVersion
from schemas import (
    UsuarioCreate, UsuarioUpdate, UsuarioResponse,
    TokenResponse, LoginRequest,
    TarjetaCreate, TarjetaUpdate, TarjetaResponse,
    TransaccionCreate, TransaccionUpdate, TransaccionResponse, AppVersionResponse,
    AdminStatsResponse
)
from utils import verify_password, hash_password, create_access_token, decode_token

# Inicializar tablas (ya creadas en BD)
async def lifespan(app: FastAPI):
    yield

app = FastAPI(title="API Nueva App", version="1.0.0", lifespan=lifespan)

import logging
logger = logging.getLogger("uvicorn")

@app.exception_handler(RequestValidationError)
async def validation_exception_handler(request, exc):
    logger.error(f"Request Validation Error: {exc.errors()} | Body: {exc.body}")
    return JSONResponse(status_code=422, content={"detail": exc.errors()})

@app.exception_handler(ResponseValidationError)
async def response_validation_exception_handler(request, exc):
    logger.error(f"Response Validation Error: {exc.errors()}")
    return JSONResponse(status_code=422, content={"detail": exc.errors()})

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

oauth2_scheme = OAuth2PasswordBearer(tokenUrl="/login")

# === Autenticación ===
async def get_current_user(token: str = Depends(oauth2_scheme), db: AsyncSession = Depends(get_db)):
    credentials = HTTPException(status_code=401, detail="Credenciales inválidas", headers={"WWW-Authenticate": "Bearer"})
    payload = decode_token(token)
    if not payload or "sub" not in payload:
        raise credentials
    user_id = uuid.UUID(payload["sub"])
    result = await db.execute(select(Usuario).where(Usuario.id == user_id))
    user = result.scalars().first()
    if not user:
        raise credentials
    return user

# === Rutas Públicas ===
@app.get("/")
def read_root():
    return {"msg": "API Nueva App corriendo. Ve a /docs para probar endpoints."}

@app.get("/app-version", response_model=AppVersionResponse)
async def obtener_version_app(db: AsyncSession = Depends(get_db)):
    result = await db.execute(select(AppVersion))
    version_record = result.scalars().first()
    if not version_record:
        return {"version": "1.0"} # Default if table is empty
    return version_record

@app.post("/login", response_model=TokenResponse)
async def login(
    data: LoginRequest,
    db: AsyncSession = Depends(get_db)
):
    result = await db.execute(select(Usuario).where(Usuario.nombre == data.nombre))
    user = result.scalars().first()
    if not user or not verify_password(data.password, user.password_hash):
        raise HTTPException(status_code=401, detail="Credenciales inválidas")
    
    # Actualizar last_login
    await db.execute(
        update(Usuario).where(Usuario.id == user.id).values(last_login=datetime.now())
    )
    await db.commit()
    
    # Nuevo: Incluir suscripcion en el JWT
    suscripcion_hasta_str = None
    if user.suscripcion_hasta:
        suscripcion_hasta_str = user.suscripcion_hasta.strftime("%Y-%m-%dT%H:%M:%S")

    token = create_access_token(data={
        "sub": str(user.id),
        "nombre": user.nombre,
        "suscripcion_activa": user.suscripcion_activa,
        "suscripcion_hasta": suscripcion_hasta_str
    })
    return TokenResponse(access_token=token)

# === CRUD Usuarios ===
@app.post("/usuarios", response_model=UsuarioResponse, status_code=201)
async def crear_usuario(
    data: UsuarioCreate,
    db: AsyncSession = Depends(get_db)
):
    # Verificar si ya existe
    result = await db.execute(select(Usuario).where(Usuario.nombre == data.nombre))
    if result.scalars().first():
        raise HTTPException(status_code=400, detail="El nombre de usuario ya existe")
    
    nuevo = Usuario(
        nombre=data.nombre,
        password_hash=hash_password(data.password),
        suscripcion_hasta=datetime.now() + timedelta(days=30)
    )
    db.add(nuevo)
    await db.commit()
    await db.refresh(nuevo)
    return nuevo

@app.get("/usuarios", response_model=list[UsuarioResponse])
async def listar_usuarios(
    db: AsyncSession = Depends(get_db),
    current_user: Usuario = Depends(get_current_user)
):
    # Join to get counts
    query = (
        select(
            Usuario,
            func.count(Tarjeta.id.distinct()).label("cantidad_tarjetas"),
            func.count(Transaccion.id.distinct()).label("cantidad_transacciones")
        )
        .select_from(Usuario)
        .outerjoin(Usuario.tarjetas)
        .outerjoin(Tarjeta.transacciones)
        .group_by(Usuario.id)
        .order_by(Usuario.fecha_creacion.desc())
    )
    
    result = await db.execute(query)
    usuarios_con_conteo = []
    for usuario, cant_tarjetas, cant_transacciones in result:
        u_dict = UsuarioResponse.model_validate(usuario).model_dump()
        u_dict["cantidad_tarjetas"] = cant_tarjetas
        u_dict["cantidad_transacciones"] = cant_transacciones
        usuarios_con_conteo.append(u_dict)
        
    return usuarios_con_conteo

@app.get("/usuarios/me", response_model=UsuarioResponse)
async def obtener_usuario_actual(
    current_user: Usuario = Depends(get_current_user)
):
    import logging
    logger = logging.getLogger("uvicorn")
    logger.info(f"DEBUG: Returning user {current_user.id} - {current_user.nombre} - Activa: {current_user.suscripcion_activa}")
    return current_user

@app.get("/usuarios/{user_id}", response_model=UsuarioResponse)
async def obtener_usuario(
    user_id: uuid.UUID,
    db: AsyncSession = Depends(get_db),
    current_user: Usuario = Depends(get_current_user)
):
    result = await db.execute(select(Usuario).where(Usuario.id == user_id))
    user = result.scalars().first()
    if not user:
        raise HTTPException(status_code=404, detail="Usuario no encontrado")
    return user

@app.put("/usuarios/{user_id}", response_model=UsuarioResponse)
async def actualizar_usuario(
    user_id: uuid.UUID,
    data: UsuarioUpdate,
    db: AsyncSession = Depends(get_db),
    current_user: Usuario = Depends(get_current_user)
):
    result = await db.execute(select(Usuario).where(Usuario.id == user_id))
    user = result.scalars().first()
    if not user:
        raise HTTPException(status_code=404, detail="Usuario no encontrado")
    
    if data.nombre is not None:
        user.nombre = data.nombre
    if data.password is not None:
        user.password_hash = hash_password(data.password)
    if data.suscripcion_activa is not None:
        user.suscripcion_activa = data.suscripcion_activa
    if data.suscripcion_hasta is not None:
        user.suscripcion_hasta = data.suscripcion_hasta
    
    await db.commit()
    await db.refresh(user)
    return user

@app.delete("/usuarios/{user_id}", status_code=200)
async def eliminar_usuario(
    user_id: uuid.UUID,
    db: AsyncSession = Depends(get_db),
    current_user: Usuario = Depends(get_current_user)
):
    result = await db.execute(select(Usuario).where(Usuario.id == user_id))
    user = result.scalars().first()
    if not user:
        raise HTTPException(status_code=404, detail="Usuario no encontrado")
    
    await db.delete(user)
    await db.commit()
    return {"msg": f"Usuario {user.nombre} eliminado"}

@app.get("/admin/stats", response_model=AdminStatsResponse)
async def obtener_estadisticas_globales(
    db: AsyncSession = Depends(get_db),
    current_user: Usuario = Depends(get_current_user)
):
    # Check if user is Rolo (Admin)
    if current_user.nombre.lower() != "rolo":
         raise HTTPException(status_code=403, detail="No tienes permisos para ver esta información")

    stmt = select(
        select(func.count()).select_from(Usuario).scalar_subquery().label("total_usuarios"),
        select(func.count()).select_from(Tarjeta).scalar_subquery().label("total_tarjetas"),
        select(func.count()).select_from(Transaccion).scalar_subquery().label("total_transacciones")
    )
    result = await db.execute(stmt)
    return result.mappings().first()

# === CRUD Tarjetas ===
@app.post("/tarjetas", response_model=TarjetaResponse, status_code=201)
async def crear_tarjeta(
    data: TarjetaCreate,
    db: AsyncSession = Depends(get_db),
    current_user: Usuario = Depends(get_current_user)
):
    if data.id is not None:
        result = await db.execute(select(Tarjeta).where(Tarjeta.id == data.id))
        existente = result.scalars().first()
        if existente:
            if existente.usuario_id != current_user.id:
                raise HTTPException(status_code=409, detail="Id de tarjeta en uso")
            return existente  # Reenvío de la app: ya estaba creada

    nueva = Tarjeta(
        id=data.id or uuid.uuid4(),
        usuario_id=current_user.id,
        nombre=data.nombre,
        numero=data.numero,
        banco=data.banco,
        moneda=data.moneda,
        limite_mensual=data.limite_mensual,
        activa=data.activa
    )
    db.add(nueva)
    await db.commit()
    await db.refresh(nueva)
    return nueva

@app.get("/tarjetas", response_model=list[TarjetaResponse])
async def listar_tarjetas(
    db: AsyncSession = Depends(get_db),
    current_user: Usuario = Depends(get_current_user)
):
    # Definir inicio del mes actual para Extracción Disponible
    now = datetime.now()
    inicio_mes = datetime(now.year, now.month, 1)

    # Query para traer tarjetas con sus cálculos
    # saldo_total: Entradas - Salidas totales (histórico)
    # consumo_mes: Salidas que afectan límite en el mes actual
    query = select(
        Tarjeta,
        func.sum(case((Transaccion.tipo == 'entrada', Transaccion.monto), else_=-Transaccion.monto)).label("saldo_total"),
        func.sum(case((
            (Transaccion.tipo == 'salida') & 
            (Transaccion.afecta_limite == True) & 
            (Transaccion.fecha >= inicio_mes), 
            Transaccion.monto
        ), else_=0)).label("consumo_mes")
    ).outerjoin(Transaccion).where(Tarjeta.usuario_id == current_user.id).group_by(Tarjeta.id)

    result = await db.execute(query)
    tarjetas_calculadas = []
    for tarjeta, saldo_total, consumo_mes in result:
        t_dict = TarjetaResponse.model_validate(tarjeta).model_dump()

        saldo_t = saldo_total if saldo_total is not None else Decimal('0.00')
        consumo_m = consumo_mes if consumo_mes is not None else Decimal('0.00')

        # Cálculos solicitados
        t_dict["saldo_tarjeta"] = saldo_t
        t_dict["extraccion_disponible"] = tarjeta.limite_mensual - consumo_m
        t_dict["deposito_disponible"] = tarjeta.limite_mensual - saldo_t - consumo_m
        
        tarjetas_calculadas.append(t_dict)

    return tarjetas_calculadas
@app.get("/tarjetas/{tarjeta_id}", response_model=TarjetaResponse)
async def obtener_tarjeta(
    tarjeta_id: uuid.UUID,
    db: AsyncSession = Depends(get_db),
    current_user: Usuario = Depends(get_current_user)
):
    result = await db.execute(
        select(Tarjeta).where(Tarjeta.id == tarjeta_id, Tarjeta.usuario_id == current_user.id)
    )
    tarjeta = result.scalars().first()
    if not tarjeta:
        raise HTTPException(status_code=404, detail="Tarjeta no encontrada")
    return tarjeta

@app.put("/tarjetas/{tarjeta_id}", response_model=TarjetaResponse)
async def actualizar_tarjeta(
    tarjeta_id: uuid.UUID,
    data: TarjetaUpdate,
    db: AsyncSession = Depends(get_db),
    current_user: Usuario = Depends(get_current_user)
):
    result = await db.execute(
        select(Tarjeta).where(Tarjeta.id == tarjeta_id, Tarjeta.usuario_id == current_user.id)
    )
    tarjeta = result.scalars().first()
    if not tarjeta:
        raise HTTPException(status_code=404, detail="Tarjeta no encontrada")
    
    if data.nombre is not None:
        tarjeta.nombre = data.nombre
    if data.numero is not None:
        tarjeta.numero = data.numero
    if data.banco is not None:
        tarjeta.banco = data.banco
    if data.moneda is not None:
        tarjeta.moneda = data.moneda
    if data.limite_mensual is not None:
        tarjeta.limite_mensual = data.limite_mensual
    if data.activa is not None:
        tarjeta.activa = data.activa
        
    await db.commit()
    await db.refresh(tarjeta)
    return tarjeta

@app.delete("/tarjetas/{tarjeta_id}", status_code=200)
async def eliminar_tarjeta(
    tarjeta_id: uuid.UUID,
    db: AsyncSession = Depends(get_db),
    current_user: Usuario = Depends(get_current_user)
):
    result = await db.execute(
        select(Tarjeta).where(Tarjeta.id == tarjeta_id, Tarjeta.usuario_id == current_user.id)
    )
    tarjeta = result.scalars().first()
    if not tarjeta:
        raise HTTPException(status_code=404, detail="Tarjeta no encontrada")
    
    await db.delete(tarjeta)
    await db.commit()
    return {"msg": f"Tarjeta {tarjeta.nombre} eliminada"}

# === CRUD Transacciones ===
@app.post("/transacciones", response_model=TransaccionResponse, status_code=201)
async def crear_transaccion(
    data: TransaccionCreate,
    db: AsyncSession = Depends(get_db),
    current_user: Usuario = Depends(get_current_user)
):
    # Validar que la tarjeta pertenezca al usuario
    result = await db.execute(
        select(Tarjeta).where(Tarjeta.id == data.tarjeta_id, Tarjeta.usuario_id == current_user.id)
    )
    if not result.scalars().first():
        raise HTTPException(status_code=404, detail="Tarjeta no encontrada")

    if data.id is not None:
        result = await db.execute(select(Transaccion).where(Transaccion.id == data.id))
        existente = result.scalars().first()
        if existente:
            if existente.tarjeta_id != data.tarjeta_id:
                raise HTTPException(status_code=409, detail="Id de transacción en uso")
            return existente  # Reenvío de la app: ya estaba creada

    nueva = Transaccion(
        id=data.id or uuid.uuid4(),
        tarjeta_id=data.tarjeta_id,
        tipo=data.tipo,
        monto=data.monto,
        descripcion=data.descripcion,
        subtipo=data.subtipo,
        afecta_limite=data.afecta_limite,
        fecha=data.fecha
    )
    db.add(nueva)
    await db.commit()
    await db.refresh(nueva)
    return nueva

@app.get("/tarjetas/{tarjeta_id}/transacciones", response_model=list[TransaccionResponse])
async def listar_transacciones(
    tarjeta_id: uuid.UUID,
    db: AsyncSession = Depends(get_db),
    current_user: Usuario = Depends(get_current_user)
):
    # Validar que la tarjeta pertenezca al usuario
    result = await db.execute(
        select(Tarjeta).where(Tarjeta.id == tarjeta_id, Tarjeta.usuario_id == current_user.id)
    )
    if not result.scalars().first():
        raise HTTPException(status_code=404, detail="Tarjeta no encontrada")
        
    result = await db.execute(select(Transaccion).where(Transaccion.tarjeta_id == tarjeta_id).order_by(Transaccion.fecha.desc()))
    return result.scalars().all()

@app.get("/tarjetas/{tarjeta_id}/transacciones/mes", response_model=list[TransaccionResponse])
async def listar_transacciones_mes(
    tarjeta_id: uuid.UUID,
    db: AsyncSession = Depends(get_db),
    current_user: Usuario = Depends(get_current_user)
):
    # Validar acceso
    result = await db.execute(select(Tarjeta).where(Tarjeta.id == tarjeta_id, Tarjeta.usuario_id == current_user.id))
    if not result.scalars().first():
        raise HTTPException(status_code=404, detail="Tarjeta no encontrada")
        
    # Filtrar por mes actual
    now = datetime.now()
    start_of_month = datetime(now.year, now.month, 1)
    
    result = await db.execute(
        select(Transaccion)
        .where(Transaccion.tarjeta_id == tarjeta_id, Transaccion.fecha >= start_of_month)
        .order_by(Transaccion.fecha.asc())
    )
    return result.scalars().all()


async def _obtener_transaccion_propia(transaccion_id: uuid.UUID, db: AsyncSession, current_user: Usuario) -> Transaccion:
    result = await db.execute(
        select(Transaccion)
        .join(Tarjeta, Transaccion.tarjeta_id == Tarjeta.id)
        .where(Transaccion.id == transaccion_id, Tarjeta.usuario_id == current_user.id)
    )
    transaccion = result.scalars().first()
    if not transaccion:
        raise HTTPException(status_code=404, detail="Transacción no encontrada")
    return transaccion

@app.put("/transacciones/{transaccion_id}", response_model=TransaccionResponse)
async def actualizar_transaccion(
    transaccion_id: uuid.UUID,
    data: TransaccionUpdate,
    db: AsyncSession = Depends(get_db),
    current_user: Usuario = Depends(get_current_user)
):
    transaccion = await _obtener_transaccion_propia(transaccion_id, db, current_user)
    if data.monto is not None:
        transaccion.monto = data.monto
    if data.descripcion is not None:
        transaccion.descripcion = data.descripcion
    if data.fecha is not None:
        transaccion.fecha = data.fecha
    await db.commit()
    await db.refresh(transaccion)
    return transaccion

@app.delete("/transacciones/{transaccion_id}", status_code=200)
async def eliminar_transaccion(
    transaccion_id: uuid.UUID,
    db: AsyncSession = Depends(get_db),
    current_user: Usuario = Depends(get_current_user)
):
    transaccion = await _obtener_transaccion_propia(transaccion_id, db, current_user)
    await db.delete(transaccion)
    await db.commit()
    return {"msg": "Transacción eliminada"}
