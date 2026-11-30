package nl.kingdomserver.hungergames.player;

import nl.kingdomserver.hungergames.storage.Database;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Persistente opslag van spelersnapshots, zodat bezittingen een crash overleven.
 */
public final class SnapshotStore {

    private final Database database;

    public SnapshotStore(Database database) {
        this.database = database;
    }

    public CompletableFuture<Void> save(UUID uuid, byte[] data) {
        String table = database.table(Database.SNAPSHOTS);
        return database.run(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(database.dialect().replaceSnapshot(table))) {
                statement.setString(1, uuid.toString());
                statement.setBytes(2, data);
                statement.setLong(3, System.currentTimeMillis());
                statement.executeUpdate();
            }
        });
    }

    public CompletableFuture<Optional<byte[]>> load(UUID uuid) {
        String table = database.table(Database.SNAPSHOTS);
        return database.supply(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("SELECT data FROM " + table + " WHERE uuid = ?")) {
                statement.setString(1, uuid.toString());
                try (ResultSet result = statement.executeQuery()) {
                    return result.next() ? Optional.of(result.getBytes(1)) : Optional.empty();
                }
            }
        });
    }

    public CompletableFuture<Void> delete(UUID uuid) {
        String table = database.table(Database.SNAPSHOTS);
        return database.run(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("DELETE FROM " + table + " WHERE uuid = ?")) {
                statement.setString(1, uuid.toString());
                statement.executeUpdate();
            }
        });
    }
}
