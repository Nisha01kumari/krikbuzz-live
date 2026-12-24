package com.krikbuzz.backend.match;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

/** Makes sure only ONE app instance runs the simulator (MySQL named lock). */
@Component
public class SimulatorLock {

    private static final Logger log = LoggerFactory.getLogger(SimulatorLock.class);
    static final String LOCK_NAME = "krikbuzz-simulator";

    private final DataSource dataSource;
    private Connection connection;   // dedicated connection, kept open
    private boolean held;

    public SimulatorLock(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** true = this instance is the leader and may simulate; false = stay on standby. */
    public synchronized boolean tryAcquire() {
        try {
            if (connection == null || !connection.isValid(2)) {
                discardConnection();                 // old one is dead, MySQL already freed its lock
                connection = dataSource.getConnection();
            }
            if (held) {
                return true;
            }
            try (PreparedStatement ps = connection.prepareStatement("SELECT GET_LOCK(?, 1)")) {
                ps.setString(1, LOCK_NAME);
                try (ResultSet rs = ps.executeQuery()) {
                    held = rs.next() && rs.getInt(1) == 1;
                }
            }
            if (held) {
                log.info("Simulator lock acquired: this instance is the leader");
            }
            return held;
        } catch (SQLException e) {
            log.warn("Simulator lock check failed: {}", e.getMessage());
            discardConnection();
            return false;
        }
    }

    @PreDestroy
    public synchronized void release() {
        discardConnection();
    }

    private void discardConnection() {
        if (connection != null) {
            if (held) {
                try (PreparedStatement ps = connection.prepareStatement("SELECT RELEASE_LOCK(?)")) {
                    ps.setString(1, LOCK_NAME);
                    ps.executeQuery().close();
                } catch (SQLException ignored) {
                    // connection is already broken: MySQL released the lock for us
                }
            }
            try {
                connection.close();
            } catch (SQLException ignored) {
                // nothing more to do
            }
        }
        connection = null;
        held = false;
    }
}