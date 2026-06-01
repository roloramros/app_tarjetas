# Fix Backend Query Ambiguity and Investigate 422 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix the `InvalidRequestError` in `listar_usuarios` by resolving join ambiguity and investigate potential causes for the `422` error in `/usuarios/me`.

**Architecture:** 
1. Refactor the `listar_usuarios` query to use `.select_from(Usuario)` and explicit relationship joins.
2. Add diagnostic logging to `/usuarios/me` to identify response validation failures.

**Tech Stack:** Python (FastAPI), SQLAlchemy (Async), Pydantic.

---

### Task 1: Fix `listar_usuarios` Join Ambiguity

**Files:**
- Modify: `api/main.py:117-123`

- [ ] **Step 1: Update query with explicit joins**

```python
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
```

### Task 2: Investigate 422 in `/usuarios/me`

**Files:**
- Modify: `api/main.py:204-208`

- [ ] **Step 1: Add logging to `obtener_usuario_actual`**

```python
@app.get("/usuarios/me", response_model=UsuarioResponse)
async def obtener_usuario_actual(
    current_user: Usuario = Depends(get_current_user)
):
    import logging
    logger = logging.getLogger("uvicorn")
    logger.info(f"DEBUG: Returning user {current_user.id} - {current_user.nombre}")
    return current_user
```

---
