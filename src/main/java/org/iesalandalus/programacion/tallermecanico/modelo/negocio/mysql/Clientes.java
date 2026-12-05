package org.iesalandalus.programacion.tallermecanico.modelo.negocio.mysql;

import org.iesalandalus.programacion.tallermecanico.modelo.TallerMecanicoExcepcion;
import org.iesalandalus.programacion.tallermecanico.modelo.dominio.Cliente;
import org.iesalandalus.programacion.tallermecanico.modelo.negocio.IClientes;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class Clientes implements IClientes {

    private static Clientes instancia;

    private Connection conexion;

    private Clientes() {
    }

    static Clientes getInstancia() {
        if (instancia == null) {
            instancia = new Clientes();
        }
        return instancia;
    }

    @Override
    public void comenzar() {
        conexion = MySQL.establecerConexion();
        if (conexion == null) {
            throw new IllegalStateException("No se ha podido conectar con la base de datos.");
        }
    }

    @Override
    public void terminar() {
        MySQL.cerrarConexion();
    }

    @Override
    public List<Cliente> get() {
        List<Cliente> clientes = new ArrayList<>();
        String sql = "SELECT * FROM clientes";

        // try-with-resources cerrará el statement y el resultSet al terminar
        try (PreparedStatement stmt = (PreparedStatement) conexion.prepareStatement(sql);
            // ejecuto la consulta
            ResultSet rs = stmt.executeQuery();) {

            // recorro el resultSet añadiendo los objetos a la lista
            while (rs.next()) {
                String dni = rs.getString("dni");
                String nombre = rs.getString("nombre");
                String telefono = rs.getString("telefono");

                Cliente cliente = new Cliente(nombre, dni, telefono);
                clientes.add(cliente);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("No se ha podido acceder a la base de datos.", e);
        }

        return clientes;
    }

    @Override
    public void insertar(Cliente cliente) throws TallerMecanicoExcepcion {
        Objects.requireNonNull(cliente, "No se puede insertar un cliente nulo.");

        List<Cliente> clientes = get();
        String sql = "INSERT INTO clientes VALUES (?, ?, ?)";

        if (clientes.contains(cliente)) {
            // el cliente ya existe
            throw new TallerMecanicoExcepcion("Ya existe un cliente con ese DNI.");
        } else {
            try (PreparedStatement stmt = (PreparedStatement) conexion.prepareStatement(sql)) {
                // parámetros de la consulta
                stmt.setString(1, cliente.getNombre());
                stmt.setString(2, cliente.getDni());
                stmt.setString(3, cliente.getTelefono());

                // ejecuto la consulta
                stmt.executeUpdate();
            } catch (SQLException e) {
                throw new TallerMecanicoExcepcion("No se ha podido insertar el cliente.");
            }
        }
    }

    @Override
    public Cliente modificar(Cliente cliente, String nombre, String telefono) throws TallerMecanicoExcepcion {
        Objects.requireNonNull(cliente, "No se puede modificar un cliente nulo.");

        // comprobamos que el cliente existe
        Cliente clienteEncontrado = buscar(cliente);

        if (clienteEncontrado == null){
            throw new TallerMecanicoExcepcion("No existe ningún cliente con ese DNI.");
        } else {
            String sql = "UPDATE clientes SET nombre = ?, telefono = ? WHERE dni = ?";

            try (PreparedStatement stmt = (PreparedStatement) conexion.prepareStatement(sql)) {
                // parámetros de la consulta
                stmt.setString(1, nombre);
                stmt.setString(2, telefono);
                stmt.setString(3, cliente.getDni());

                // si el nombre o telefono es nulo no lo cambiamos
                if (nombre == null || nombre.isBlank()) {
                    stmt.setString(1, clienteEncontrado.getNombre());
                }
                if (telefono == null || telefono.isBlank()) {
                    stmt.setString(2, clienteEncontrado.getTelefono());
                }

                // ejecuto la consulta
                int filas = stmt.executeUpdate();
                if (filas == 0) {
                    throw new TallerMecanicoExcepcion("No se ha podido modificar el cliente.");
                }

                clienteEncontrado = buscar(cliente);
            } catch (SQLException e) {
                throw new TallerMecanicoExcepcion("No se ha podido modificar el cliente.");
            }
        }

        return clienteEncontrado;
    }

    @Override
    public Cliente buscar(Cliente cliente) {
        Objects.requireNonNull(cliente, "No se puede buscar un cliente nulo.");

        String sql = "SELECT * FROM clientes WHERE dni = ?";
        Cliente clienteEncontrado = null;

        try (PreparedStatement stmt = (PreparedStatement) conexion.prepareStatement(sql)) {
            // parámetro
            stmt.setString(1, cliente.getDni());

            // ejecuto consulta
             try (ResultSet rs = stmt.executeQuery();) {

                 if (rs.next()) {
                     String dni = rs.getString("dni");
                     String nombre = rs.getString("nombre");
                     String telefono = rs.getString("telefono");

                     clienteEncontrado = new Cliente(nombre, dni, telefono);
                 }
             }
        } catch (SQLException e) {
            throw new IllegalStateException("No se ha podido acceder a la base de datos.", e);
        }

        return clienteEncontrado;
    }

    @Override
    public void borrar(Cliente cliente) throws TallerMecanicoExcepcion {
        Objects.requireNonNull(cliente, "No se puede borrar un cliente nulo.");

        // comprobamos que el cliente existe
        Cliente clienteEncontrado = buscar(cliente);

        if (clienteEncontrado == null) {
            throw new TallerMecanicoExcepcion("No existe ningún cliente con ese DNI.");
        } else {
            String sqlSelect = "SELECT 1 FROM trabajos WHERE cliente = ?";

            try (PreparedStatement stmtSelect = (PreparedStatement) conexion.prepareStatement(sqlSelect)) {
                // parámetro
                stmtSelect.setString(1, clienteEncontrado.getDni());

                // ejecuto consulta
                try (ResultSet rs = stmtSelect.executeQuery();) {

                    // compruebo si el cliente tiene trabajos realizados
                    if (rs.next()) {
                        throw new TallerMecanicoExcepcion("No se puede borrar un cliente que ya ha realizado trabajos.");
                    }
                }
            } catch (SQLException e) {
                throw new TallerMecanicoExcepcion("No se ha podido borrar el cliente.");
            }

            // si no tiene trabajos lo elimino
            String sqlDelete = "DELETE FROM clientes WHERE dni = ?";

            try (PreparedStatement stmtDelete = (PreparedStatement) conexion.prepareStatement(sqlDelete);) {
                // parámetro
                stmtDelete.setString(1, clienteEncontrado.getDni());

                // elimino cliente, ejecuto consulta
                int filas = stmtDelete.executeUpdate();
                if (filas == 0) {
                    throw new TallerMecanicoExcepcion("No se ha podido borrar el cliente.");
                }
            } catch (SQLException e) {
                throw new TallerMecanicoExcepcion("No se ha podido borrar el cliente.");
            }
        }
    }
}
