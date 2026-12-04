package com.codram.limitx.data.local.dao;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.codram.limitx.data.local.entity.SyncQueueEntity;

import java.util.List;

@Dao
public interface SyncQueueDao {
    @Query("SELECT * FROM sync_queue WHERE estado = 'PENDIENTE' ORDER BY creadoEn ASC")
    List<SyncQueueEntity> getPendientes();

    @Insert
    long insert(SyncQueueEntity item);

    @Update
    void update(SyncQueueEntity item);

    @Delete
    void delete(SyncQueueEntity item);

    @Query("DELETE FROM sync_queue WHERE localId = :localId")
    void deleteByLocalId(String localId);

    /** Devuelve a la cola los cambios que se quedaron a medio enviar (app cerrada durante el envío). */
    @Query("UPDATE sync_queue SET estado = 'PENDIENTE' WHERE estado = 'ENVIANDO'")
    void reiniciarEnviando();

    /** Cambios que el servidor rechazó y que hay que enseñar al usuario. */
    @Query("SELECT * FROM sync_queue WHERE estado = 'ERROR' ORDER BY creadoEn ASC")
    List<SyncQueueEntity> getRechazados();

    @Query("DELETE FROM sync_queue WHERE estado = 'ERROR'")
    void deleteRechazados();

    @Query("UPDATE sync_queue SET estado = 'PENDIENTE', errorDetalle = NULL, intentos = 0 WHERE estado = 'ERROR'")
    void reintentarRechazados();

    /** Cambios que aún no han llegado al servidor (en cola o enviándose). */
    @Query("SELECT COUNT(*) FROM sync_queue WHERE estado IN ('PENDIENTE', 'ENVIANDO')")
    int countSinSubir();

    @Query("SELECT COUNT(*) FROM sync_queue WHERE estado = 'PENDIENTE'")
    int countPendientes();
}
