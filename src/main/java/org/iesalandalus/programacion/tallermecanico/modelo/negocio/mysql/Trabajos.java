package org.iesalandalus.programacion.tallermecanico.modelo.negocio.mysql;

import org.iesalandalus.programacion.tallermecanico.modelo.TallerMecanicoExcepcion;
import org.iesalandalus.programacion.tallermecanico.modelo.dominio.*;
import org.iesalandalus.programacion.tallermecanico.modelo.negocio.ITrabajos;

import java.sql.*;
import java.time.LocalDate;
import java.util.*;

public class Trabajos implements ITrabajos {

    private static Trabajos instancia;

    private Connection conexion;

    private Trabajos() {
    }

    static Trabajos getInstancia() {
        if (instancia == null) {
            instancia = new Trabajos();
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

    private Trabajo construirTrabajo(ResultSet rs) throws SQLException {
        String dni = rs.getString("cliente");
        String matricula = rs.getString("vehiculo");
        LocalDate fechaInicio = rs.getObject("fechaInicio", LocalDate.class);
        LocalDate fechaFin = rs.getObject("fechaFin", LocalDate.class); // puede ser null
        int horas = rs.getInt("horas");
        boolean horasNulas = rs.wasNull();
        float precioMaterial = rs.getFloat("precioMaterial");
        boolean precioNulo = rs.wasNull();
        String tipo = rs.getString("tipo");

        Cliente cliente = Clientes.getInstancia().buscar(Cliente.get(dni));
        Vehiculo vehiculo = Vehiculos.getInstancia().buscar(Vehiculo.get(matricula));

        Trabajo trabajo;
        if (tipo.equals("Revisión")) {
            trabajo = new Revision(cliente, vehiculo, fechaInicio);
        } else {
            trabajo = new Mecanico(cliente, vehiculo, fechaInicio);
        }

        try {
            if (!horasNulas) {
                trabajo.anadirHoras(horas);
            }
            if (trabajo instanceof Mecanico mecanico && !precioNulo) {
                mecanico.anadirPrecioMaterial(precioMaterial);
            }
            if (fechaFin != null) {
                trabajo.cerrar(fechaFin);
            }
        } catch (TallerMecanicoExcepcion e) {
            System.out.println(e.getMessage());
        }

        return trabajo;
    }

    @Override
    public List<Trabajo> get() {
        List<Trabajo> trabajos = new ArrayList<>();
        String sql = "SELECT * FROM trabajos";

        try (PreparedStatement stmt = conexion.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                trabajos.add(construirTrabajo(rs));
            }

        } catch (SQLException e) {
            throw new IllegalStateException("No se ha podido acceder a la base de datos.", e);
        }

        return trabajos;
    }

    @Override
    public List<Trabajo> get(Cliente cliente) {
        Objects.requireNonNull(cliente, "No se pueden buscar trabajos de un cliente nulo.");

        List<Trabajo> trabajos = get();
        List<Trabajo> trabajosCliente = new ArrayList<>();

        // si el trabajo pertenece al cliente lo añado a la lista
        for (Trabajo trabajo : trabajos) {
            if (trabajo.getCliente().equals(cliente)) trabajosCliente.add(trabajo);
        }

        return trabajosCliente;
    }

    @Override
    public List<Trabajo> get(Vehiculo vehiculo) {
        Objects.requireNonNull(vehiculo, "No se pueden buscar trabajos de un vehículo nulo.");

        List<Trabajo> trabajos = get();
        List<Trabajo> trabajosVehiculo = new ArrayList<>();

        // si el trabajo pertenece al vehículo lo añado a la lista
        for (Trabajo trabajo : trabajos) {
            if (trabajo.getVehiculo().equals(vehiculo)) trabajosVehiculo.add(trabajo);
        }

        return trabajosVehiculo;
    }

    @Override
    public Map<TipoTrabajo, Integer> getEstadisticasMensuales(LocalDate mes) {
        Objects.requireNonNull(mes, "El mes no puede ser nulo.");

        List<Trabajo> trabajos = get();
        Map<TipoTrabajo, Integer> estadisticas = inicializarEstadisticas();

        // recorre todos los trabajos
        for (Trabajo trabajo : trabajos) {
            LocalDate fecha = trabajo.getFechaInicio();
            // si la fecha coincide con la que nos pasan, mira el tipo y lo suma
            if (fecha.getMonthValue() == mes.getMonthValue() && fecha.getYear() == mes.getYear()) {
                TipoTrabajo tipoTrabajo = TipoTrabajo.get(trabajo);
                estadisticas.put(tipoTrabajo, estadisticas.get(tipoTrabajo) + 1);
            }
        }

        return estadisticas;
    }

    private Map<TipoTrabajo, Integer> inicializarEstadisticas() {
        // crea el mapa con trabajos mecánicos y de revisión a 0
        Map<TipoTrabajo, Integer> estadisticas = new EnumMap<>(TipoTrabajo.class);
        for (TipoTrabajo tipoTrabajo : TipoTrabajo.values()) {
            estadisticas.put(tipoTrabajo, 0);
        }
        return estadisticas;
    }

    @Override
    public void insertar(Trabajo trabajo) throws TallerMecanicoExcepcion {
        Objects.requireNonNull(trabajo, "No se puede insertar un trabajo nulo.");

        // inserta trabajo, si no existe
        List<Trabajo> trabajos = get();
        if (trabajos.contains(trabajo)) {
            throw new TallerMecanicoExcepcion("El trabajo a insertar ya existe.");
        }
        comprobarTrabajo( trabajo.getCliente(), trabajo.getVehiculo(), trabajo.getFechaInicio());

        // inserción
        String sql = "INSERT INTO trabajos VALUES (?, ?, ?, ?, ?, ?, ?)";

        try (PreparedStatement stmt = conexion.prepareStatement(sql)) {
            // parámetros
            stmt.setString(1, trabajo.getCliente().getDni());
            stmt.setString(2, trabajo.getVehiculo().matricula());
            stmt.setObject(3, trabajo.getFechaInicio());
            if (trabajo.estaCerrado()) {
                stmt.setObject(4, trabajo.getFechaFin());
            } else {
                stmt.setNull(4, Types.DATE);
            }
            stmt.setString(5, trabajo instanceof Revision? "Revisión" : "Mecánico");
            if (trabajo.getHoras() != 0) {
                stmt.setInt(6, trabajo.getHoras());
            } else {
                stmt.setNull(6, Types.INTEGER);
            }
            if (trabajo instanceof Mecanico mecanico && mecanico.getPrecioMaterial() > 0) {
                stmt.setFloat(7, mecanico.getPrecioMaterial());
            } else {
                stmt.setNull(7, Types.FLOAT);
            }

            int filas = stmt.executeUpdate();
            if (filas == 0) {
                throw new TallerMecanicoExcepcion("No se ha podido insertar el trabajo.");
            }
        } catch (SQLException e) {
            throw new TallerMecanicoExcepcion("No se ha podido insertar el trabajo.");
        }
    }

    private void comprobarTrabajo(Cliente cliente, Vehiculo vehiculo, LocalDate fechaInicio) throws TallerMecanicoExcepcion {
        List<Trabajo> trabajos = get();

        for (Trabajo trabajo : trabajos) {
            if (!trabajo.estaCerrado()) {
                // ya hay un trabajo activo para el cliente o vehículo
                if (trabajo.getCliente().equals(cliente)) {
                    throw new TallerMecanicoExcepcion("El cliente tiene otro trabajo en curso.");
                } else if (trabajo.getVehiculo().equals(vehiculo)) {
                    throw new TallerMecanicoExcepcion("El vehículo está actualmente en el taller.");
                }
            } else {
                // hay un trabajo cerrado anterior para el cliente o vehículo
                if (trabajo.getCliente().equals(cliente) && !fechaInicio.isAfter(trabajo.getFechaFin())) {
                    throw new TallerMecanicoExcepcion("El cliente tiene otro trabajo posterior.");
                } else if (trabajo.getVehiculo().equals(vehiculo) && !fechaInicio.isAfter(trabajo.getFechaFin())) {
                    throw new TallerMecanicoExcepcion("El vehículo tiene otro trabajo posterior.");
                }
            }
        }
    }

    private Trabajo getTrabajoAbierto(Vehiculo vehiculo) throws TallerMecanicoExcepcion {
        Objects.requireNonNull(vehiculo, "No puedo operar sobre un vehículo nulo.");

        List<Trabajo> trabajos = get();
        Trabajo trabajoEncontrado = null;

        // busco un trabajo abierto que corresponda al vehículo del trabajo que buscamos
        for (Trabajo trabajo : trabajos) {
            if (trabajoEncontrado == null && trabajo.getVehiculo().equals(vehiculo) && !trabajo.estaCerrado()) {
                trabajoEncontrado = trabajo;
            }
        }

        if (trabajoEncontrado == null) throw new TallerMecanicoExcepcion("No existe ningún trabajo abierto para ese vehículo.");
        return trabajoEncontrado;
    }

    @Override
    public Trabajo anadirHoras(Trabajo trabajo, int horas) throws TallerMecanicoExcepcion {
        Objects.requireNonNull(trabajo, "No se puede añadir horas a un trabajo nulo.");

        // busco un trabajo abierto que corresponda al vehículo del trabajo que nos pasan
        Trabajo trabajoEncontrado = getTrabajoAbierto(trabajo.getVehiculo());
        trabajoEncontrado.anadirHoras(horas);

        // actualizo
        String sql = "UPDATE trabajos SET horas = ? WHERE cliente = ? AND vehiculo = ? AND fechaInicio = ?";

        try (PreparedStatement stmt = conexion.prepareStatement(sql)){
            // parámetros de la consulta
            stmt.setInt(1, trabajoEncontrado.getHoras());
            stmt.setString(2, trabajoEncontrado.getCliente().getDni());
            stmt.setString(3, trabajoEncontrado.getVehiculo().matricula());
            stmt.setObject(4, trabajoEncontrado.getFechaInicio());

            // ejecuto la consulta
            int filas = stmt.executeUpdate();
            if (filas == 0) {
                throw new TallerMecanicoExcepcion("No se han podido añadir las horas al trabajo.");
            }
        } catch (SQLException e) {
            throw new TallerMecanicoExcepcion("No se puede añadir las horas al trabajo.");
        }

        return trabajoEncontrado;
    }

    @Override
    public Trabajo anadirPrecioMaterial(Trabajo trabajo, float precioMaterial) throws TallerMecanicoExcepcion {
        Objects.requireNonNull(trabajo, "No se puede añadir precio del material a un trabajo nulo.");

        // busco un trabajo abierto que corresponda al vehículo del trabajo que nos pasan
        Trabajo trabajoEncontrado = getTrabajoAbierto(trabajo.getVehiculo());
        if (trabajoEncontrado instanceof Mecanico mecanico) {
            mecanico.anadirPrecioMaterial(precioMaterial);
        } else {
            throw new TallerMecanicoExcepcion("No se puede añadir precio del material a este tipo de trabajo.");
        }

        String sql = "UPDATE trabajos SET precioMaterial = ? WHERE cliente = ? AND vehiculo = ? AND fechaInicio = ?";

        try (PreparedStatement stmt = conexion.prepareStatement(sql)) {
            stmt.setFloat(1, ((Mecanico) trabajoEncontrado).getPrecioMaterial());
            stmt.setString(2, trabajoEncontrado.getCliente().getDni());
            stmt.setString(3, trabajoEncontrado.getVehiculo().matricula());
            stmt.setObject(4, trabajoEncontrado.getFechaInicio());

            int filas = stmt.executeUpdate();
            if (filas == 0) {
                throw new TallerMecanicoExcepcion("No se ha podido añadir el precio del material al trabajo.");
            }
        } catch (SQLException e) {
            throw new TallerMecanicoExcepcion("No se ha podido añadir el precio del material al trabajo.");
        }

        return trabajoEncontrado;
    }

    @Override
    public Trabajo cerrar(Trabajo trabajo, LocalDate fechaFin) throws TallerMecanicoExcepcion {
        Objects.requireNonNull(trabajo, "No se puede cerrar un trabajo nulo.");

        // busco un trabajo abierto que corresponda al vehículo del trabajo que nos pasan
        Trabajo trabajoEncontrado = getTrabajoAbierto(trabajo.getVehiculo());
        trabajoEncontrado.cerrar(fechaFin);

        String sql = "UPDATE trabajos SET fechaFin = ? WHERE cliente = ? AND vehiculo = ? AND fechaInicio = ?";

        try (PreparedStatement stmt = conexion.prepareStatement(sql)) {
            stmt.setObject(1, trabajoEncontrado.getFechaFin());
            stmt.setString(2, trabajoEncontrado.getCliente().getDni());
            stmt.setString(3, trabajoEncontrado.getVehiculo().matricula());
            stmt.setObject(4, trabajoEncontrado.getFechaInicio());

            int filas = stmt.executeUpdate();
            if (filas == 0) {
                throw new TallerMecanicoExcepcion("No se ha podido cerrar el trabajo.");
            }
        } catch (SQLException e) {
            throw new TallerMecanicoExcepcion("No se ha podido cerrar el trabajo.");
        }

        return trabajoEncontrado;
    }

    @Override
    public Trabajo buscar(Trabajo trabajo) {
        Objects.requireNonNull(trabajo, "No se puede buscar un trabajo nulo.");

        String sql = "SELECT * FROM trabajos WHERE cliente = ? AND vehiculo = ? AND fechaInicio = ?";
        Trabajo trabajoEncontrado = null;

        try (PreparedStatement stmt = conexion.prepareStatement(sql)) {
            stmt.setString(1, trabajo.getCliente().getDni());
            stmt.setString(2, trabajo.getVehiculo().matricula());
            stmt.setObject(3, trabajo.getFechaInicio());

            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    trabajoEncontrado = construirTrabajo(rs);
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("No se ha podido acceder a la base de datos.", e);
        }

        return trabajoEncontrado;
    }

    @Override
    public void borrar(Trabajo trabajo) throws TallerMecanicoExcepcion {
        Objects.requireNonNull(trabajo, "No se puede borrar un trabajo nulo.");

        if (buscar(trabajo) == null) {
            throw new TallerMecanicoExcepcion("El trabajo a eliminar no existe.");
        }

        String sql = "DELETE FROM trabajos WHERE cliente = ? AND vehiculo = ? AND fechaInicio = ?";

        try (PreparedStatement stmt = conexion.prepareStatement(sql)) {
            stmt.setString(1, trabajo.getCliente().getDni());
            stmt.setString(2, trabajo.getVehiculo().matricula());
            stmt.setObject(3, trabajo.getFechaInicio());

            int filas = stmt.executeUpdate();
            if (filas == 0) {
                throw new TallerMecanicoExcepcion("No se ha podido borrar el trabajo.");
            }
        } catch (SQLException e) {
            throw new TallerMecanicoExcepcion("No se ha podido borrar el trabajo.");
        }
    }
}
