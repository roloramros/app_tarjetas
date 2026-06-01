# Licencia offline via JWT Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Update the FastAPI backend to include subscription claims in the JWT and increase the token expiration time to 7 days to support offline license verification.

**Architecture:** Modify the JWT creation utility and the login endpoint to include `suscripcion_activa` and `suscripcion_hasta` in the token payload.

**Tech Stack:** FastAPI, Python, Jose (JWT), SQLAlchemy.

---

### Task 1: Update JWT expiration time

**Files:**
- Modify: `api/utils.py`

- [ ] **Step 1: Update ACCESS_TOKEN_EXPIRE_MINUTES**
Change the default expiration to 10080 minutes (7 days).

```python
# api/utils.py
# (Verify it is set to 10080)
ACCESS_TOKEN_EXPIRE_MINUTES = int(os.getenv("JWT_EXPIRE_MINUTES", "10080"))
```

### Task 2: Update /login endpoint with subscription claims

**Files:**
- Modify: `api/main.py`

- [ ] **Step 1: Include subscription claims in JWT**
Update the `/login` endpoint to format `suscripcion_hasta` and include it along with `suscripcion_activa` in the JWT data.

```python
# api/main.py (POST /login)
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
```

- [ ] **Step 2: Verify changes**
Read the files to ensure the changes were applied correctly.
