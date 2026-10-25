package com.lirmo.multitenate.controlplane.tenant.infrastructure.adapter;

import java.sql.Connection;
import java.sql.SQLException;

public interface AdminConnectionFactory {
  Connection openConnection(String host, int port, String database) throws SQLException;
}