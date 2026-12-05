package org.iesalandalus.programacion.tallermecanico.modelo.negocio.mysql;

import org.iesalandalus.programacion.tallermecanico.modelo.TallerMecanicoExcepcion;
import org.iesalandalus.programacion.tallermecanico.modelo.dominio.Vehiculo;
import org.iesalandalus.programacion.tallermecanico.modelo.negocio.IVehiculos;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class Vehiculos implements IVehiculos {

    private static Vehiculos instancia;

    private Connection conexion;

    private Vehiculos() {
    }

    static Vehiculos getInstancia() {
        if (instancia == null) {
            instancia = new Vehiculos();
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
    public List<Vehiculo> get() {
        List<Vehiculo> vehiculos = new ArrayList<>();
        String sql = "SELECT * FROM vehiculos";

        // try-with-resources cerrará el statement y el resultSet al terminar
        try (PreparedStatement stmt = (PreparedStatement) conexion.prepareStatement(sql);
             // ejecuto la consulta
             ResultSet rs = stmt.executeQuery();) {

            // recorro el resultSet añadiendo los objetos a la lista
            while (rs.next()) {
                String matricula = rs.getString("matricula");
                String marca = rs.getString("marca");
                String modelo = rs.getString("modelo");

                Vehiculo vehiculo = new Vehiculo(marca, modelo, matricula);
                vehiculos.add(vehiculo);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("No se ha podido acceder a la base de datos.", e);
        }

        return vehiculos;
    }

    @Override
    public void insertar(Vehiculo vehiculo) throws TallerMecanicoExcepcion {
        Objects.requireNonNull(vehiculo, "No se puede insertar un vehículo nulo.");

        List<Vehiculo> vehiculos = get();
        String sql = "INSERT INTO vehiculos VALUES (?, ?, ?)";

        if (vehiculos.contains(vehiculo)) {
            // el vehículo ya existe
            throw new TallerMecanicoExcepcion("Ya existe un vehículo con esa matrícula.");
        } else {
            try (PreparedStatement stmt = (PreparedStatement) conexion.prepareStatement(sql)) {
                // parámetros de la consulta
                stmt.setString(1, vehiculo.marca());
                stmt.setString(2, vehiculo.modelo());
                stmt.setString(3, vehiculo.matricula());

                // ejecuto la consulta
                stmt.executeUpdate();
            } catch (SQLException e) {
                throw new TallerMecanicoExcepcion("No se ha podido insertar el vehículo.");
            }
        }
    }

    @Override
    public Vehiculo buscar(Vehiculo vehiculo) {
        Objects.requireNonNull(vehiculo, "No se puede buscar un vehículo nulo.");

        String sql = "SELECT * FROM vehiculos WHERE matricula = ?";
        Vehiculo vehiculoEncontrado = null;

        try (PreparedStatement stmt = (PreparedStatement) conexion.prepareStatement(sql)) {
            // parámetro
            stmt.setString(1, vehiculo.matricula());

            // ejecuto consulta
            try (ResultSet rs = stmt.executeQuery();) {

                if (rs.next()) {
                    String matricula = rs.getString("matricula");
                    String marca = rs.getString("marca");
                    String modelo = rs.getString("modelo");

                    vehiculoEncontrado = new Vehiculo(marca, modelo, matricula);
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("No se ha podido acceder a la base de datos.", e);
        }

        return vehiculoEncontrado;
    }

    @Override
    public void borrar(Vehiculo vehiculo) throws TallerMecanicoExcepcion {
        Objects.requireNonNull(vehiculo, "No se puede borrar un vehículo nulo.");

        // comprobamos que el vehículo existe
        Vehiculo vehiculoEncontrado = buscar(vehiculo);

        if (vehiculoEncontrado == null) {
            throw new TallerMecanicoExcepcion("No existe ningún vehículo con esa matrícula.");

        } else {
            String sqlSelect = "SELECT 1 FROM trabajos WHERE vehiculo = ?";

            try (PreparedStatement stmtSelect = (PreparedStatement) conexion.prepareStatement(sqlSelect)) {
                // parámetro
                stmtSelect.setString(1, vehiculoEncontrado.matricula());

                // ejecuto consulta
                try (ResultSet rs = stmtSelect.executeQuery();) {

                    // compruebo si el vehículo tiene trabajos realizados
                    if (rs.next()) {
                        throw new TallerMecanicoExcepcion("No se puede borrar un vehículo que ya ha realizado trabajos.");
                    }
                }
            } catch (SQLException e) {
                throw new TallerMecanicoExcepcion("No se ha podido borrar el vehículo.");
            }

            // si no tiene trabajos lo elimino
            String sqlDelete = "DELETE FROM vehiculos WHERE matricula = ?";

            try (PreparedStatement stmtDelete = (PreparedStatement) conexion.prepareStatement(sqlDelete);) {
                // parámetro
                stmtDelete.setString(1, vehiculoEncontrado.matricula());

                // elimino vehículo, ejecuto consulta
                int filas = stmtDelete.executeUpdate();
                if (filas == 0) {
                    throw new TallerMecanicoExcepcion("No se ha podido borrar el vehículo.");
                }
            } catch (SQLException e) {
                throw new TallerMecanicoExcepcion("No se ha podido borrar el vehículo.");
            }
        }
    }
}
