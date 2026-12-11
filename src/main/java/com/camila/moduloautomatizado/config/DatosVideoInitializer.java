package com.camila.moduloautomatizado.config;

import com.camila.moduloautomatizado.model.entity.Ambiente;
import com.camila.moduloautomatizado.model.entity.Reserva;
import com.camila.moduloautomatizado.model.entity.ReservaEstado;
import com.camila.moduloautomatizado.model.entity.ReservaUsuario;
import com.camila.moduloautomatizado.model.entity.Usuario;

import com.camila.moduloautomatizado.model.enums.EstadoReserva;
import com.camila.moduloautomatizado.model.enums.RolEnReserva;
import com.camila.moduloautomatizado.model.enums.RolUsuario;

import com.camila.moduloautomatizado.model.rule.ReglasControlOcupacion;

import com.camila.moduloautomatizado.repository.AmbienteRepository;
import com.camila.moduloautomatizado.repository.ReservaRepository;
import com.camila.moduloautomatizado.repository.ReservaEstadoRepository;
import com.camila.moduloautomatizado.repository.ReservaUsuarioRepository;
import com.camila.moduloautomatizado.repository.UsuarioRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Locale;

@Component
@ConditionalOnProperty(
        name = "app.demo-video.enabled",
        havingValue = "true"
)
public class DatosVideoInitializer {

    private final UsuarioRepository usuarioRepository;
    private final AmbienteRepository ambienteRepository;
    private final ReservaRepository reservaRepository;
    private final ReservaUsuarioRepository reservaUsuarioRepository;
    private final ReservaEstadoRepository reservaEstadoRepository;

    @Value("${app.demo-video.run-id:1}")
    private int runId;

    @Value("${app.demo-video.liberacion-segundos:85}")
    private long segundosLiberacion;

    public DatosVideoInitializer(
            UsuarioRepository usuarioRepository,
            AmbienteRepository ambienteRepository,
            ReservaRepository reservaRepository,
            ReservaUsuarioRepository reservaUsuarioRepository,
            ReservaEstadoRepository reservaEstadoRepository) {

        this.usuarioRepository = usuarioRepository;
        this.ambienteRepository = ambienteRepository;
        this.reservaRepository = reservaRepository;
        this.reservaUsuarioRepository = reservaUsuarioRepository;
        this.reservaEstadoRepository = reservaEstadoRepository;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void prepararDatos() {

        // ==========================================
        // 1. VALIDAR CONFIGURACION
        // ==========================================

        if (runId < 1 || runId > 999) {
            throw new IllegalArgumentException(
                    "El run-id debe estar entre 1 y 999."
            );
        }

        long toleranciaSegundos =
                ReglasControlOcupacion.MINUTOS_TOLERANCIA * 60L;

        if (segundosLiberacion < 1
                || segundosLiberacion >= toleranciaSegundos) {

            throw new IllegalArgumentException(
                    "El tiempo de liberacion no es valido."
            );
        }

        // ==========================================
        // 2. OBTENER DATOS BASE
        // ==========================================

        Usuario administrador = usuarioRepository
                .findByCodigoUniversitario("ADM0000001")
                .orElseThrow(() -> new IllegalStateException(
                        "No existe el administrador de datos base."
                ));

        Ambiente ambienteOcupacion = ambienteRepository
                .findByCodigo("CCSS-AMB-001")
                .orElseThrow(() -> new IllegalStateException(
                        "No existe CCSS-AMB-001."
                ));

        Ambiente ambienteLiberacion = ambienteRepository
                .findByCodigo("CCSS-AMB-002")
                .orElseThrow(() -> new IllegalStateException(
                        "No existe CCSS-AMB-002."
                ));

        // ==========================================
        // 3. GENERAR CODIGOS DE RESERVA
        // ==========================================

        String codigoOcupacion = String.format(
                Locale.ROOT,
                "DEMO-O%03d",
                runId
        );

        String codigoLiberacion = String.format(
                Locale.ROOT,
                "DEMO-L%03d",
                runId
        );

        // No se reutilizan reservas de otra grabacion.
        if (reservaRepository
                .findByCodigoReserva(codigoOcupacion)
                .isPresent()) {

            throw new IllegalStateException(
                    "Ya existe " + codigoOcupacion
                            + ". Cambie app.demo-video.run-id."
            );
        }

        if (reservaRepository
                .findByCodigoReserva(codigoLiberacion)
                .isPresent()) {

            throw new IllegalStateException(
                    "Ya existe " + codigoLiberacion
                            + ". Cambie app.demo-video.run-id."
            );
        }

        // ==========================================
        // 4. CALCULAR HORARIOS
        // ==========================================

        LocalDateTime ahora = LocalDateTime.now();

        int toleranciaMinutos =
                ReglasControlOcupacion.MINUTOS_TOLERANCIA;

        // Reserva A:
        // Inicio reciente para permitir los escaneos.
        LocalDateTime inicioOcupacion =
                ahora.minusMinutes(1);

        // Reserva B:
        // El limite de tolerancia ocurrira en segundosLiberacion segundos despues.
        LocalDateTime inicioLiberacion = ahora
                .plusSeconds(segundosLiberacion)
                .minusMinutes(toleranciaMinutos);

        // ==========================================
        // 5. CREAR RESERVA DE OCUPACION
        // ==========================================

        Reserva reservaOcupacion = crearReserva(
                codigoOcupacion,
                ambienteOcupacion,
                inicioOcupacion,
                administrador
        );

        // ==========================================
        // 6. CREAR RESERVA DE LIBERACION
        // ==========================================

        Reserva reservaLiberacion = crearReserva(
                codigoLiberacion,
                ambienteLiberacion,
                inicioLiberacion,
                administrador
        );

        // ==========================================
        // 7. ASOCIAR TRES ESTUDIANTES A RESERVA A
        // ==========================================

        for (int i = 1; i <= 3; i++) {

            Usuario estudiante = crearEstudiante(
                    i,
                    administrador,
                    ahora
            );

            RolEnReserva rol = i == 1
                    ? RolEnReserva.RESPONSABLE
                    : RolEnReserva.INTEGRANTE;

            asociarEstudiante(
                    reservaOcupacion,
                    estudiante,
                    rol,
                    ahora,
                    administrador
            );
        }

        // ==========================================
        // 8. ASOCIAR RESPONSABLE A RESERVA B
        // ==========================================

        // Este estudiante NO debe validar su ingreso. Asi la reserva sera liberada automaticamente.

        Usuario responsableLiberacion = crearEstudiante(
                4,
                administrador,
                ahora
        );

        asociarEstudiante(
                reservaLiberacion,
                responsableLiberacion,
                RolEnReserva.RESPONSABLE,
                ahora,
                administrador
        );

        // ==========================================
        // 9. MOSTRAR DATOS EN CONSOLA
        // ==========================================

        System.out.println();
        System.out.println("======================================");
        System.out.println(" DATOS DEL VIDEO PREPARADOS");
        System.out.println("======================================");

        System.out.println("Ejecucion: " + runId);

        System.out.println();
        System.out.println("RESERVA A - OCUPACION");
        System.out.println("Codigo: " + codigoOcupacion);
        System.out.println("Ambiente: CCSS-AMB-001");
        System.out.println("Punto: PVAL-CCSS-001");
        System.out.println("Cantidad minima: "
                + ambienteOcupacion.getCantidadMinima());

        for (int i = 1; i <= 3; i++) {
            System.out.println(
                    "DNI estudiante " + i
                            + ": " + generarDni(i)
            );
        }

        System.out.println();
        System.out.println("RESERVA B - LIBERACION");
        System.out.println("Codigo: " + codigoLiberacion);
        System.out.println("Ambiente: CCSS-AMB-002");
        System.out.println("Sin validaciones de ingreso");
        System.out.println(
                "Limite de tolerancia: "
                        + inicioLiberacion.plusMinutes(toleranciaMinutos)
        );

        System.out.println();
        System.out.println("======================================");
        System.out.println();
    }

    // ==============================================
    // CREAR RESERVA
    // ==============================================

    private Reserva crearReserva(
            String codigo,
            Ambiente ambiente,
            LocalDateTime inicio,
            Usuario administrador) {

        LocalDateTime creacion =
                inicio.minusMinutes(5);

        Reserva reserva = new Reserva();

        reserva.setCodigoReserva(codigo);
        reserva.setAmbiente(ambiente);

        reserva.setFechaHoraInicio(inicio);
        reserva.setFechaHoraFin(
                inicio.plusHours(1)
        );

        reserva.setToleranciaMinutos(
                ReglasControlOcupacion.MINUTOS_TOLERANCIA
        );

        reserva.setFechaCreacion(creacion);
        reserva.setUsuarioCreacion(administrador);

        reserva = reservaRepository.save(reserva);

        // Registrar estado inicial VIGENTE.
        ReservaEstado estadoInicial =
                new ReservaEstado();

        estadoInicial.setReserva(reserva);
        estadoInicial.setEstadoReserva(
                EstadoReserva.VIGENTE
        );

        estadoInicial.setMotivo(
                "Reserva simulada para video"
        );

        estadoInicial.setFechaHoraEstado(creacion);
        estadoInicial.setFechaCreacion(creacion);
        estadoInicial.setUsuarioCreacion(administrador);

        reservaEstadoRepository.save(estadoInicial);

        return reserva;
    }

    // ==============================================
    // CREAR ESTUDIANTE
    // ==============================================

    private Usuario crearEstudiante(
            int numero,
            Usuario administrador,
            LocalDateTime ahora) {

        String codigoUniversitario =
                String.format(
                        Locale.ROOT,
                        "DEM%03d%04d",
                        runId,
                        numero
                );

        String dni = generarDni(numero);

        if (usuarioRepository
                .findByCodigoUniversitario(codigoUniversitario)
                .isPresent()) {

            throw new IllegalStateException(
                    "Ya existe el estudiante "
                            + codigoUniversitario
            );
        }

        String[] nombres = {
                "Laura",
                "Marco",
                "Paula",
                "Daniela"
        };

        String[] apellidos = {
                "Medina",
                "Ruiz",
                "Soto",
                "Rojas"
        };

        Usuario estudiante = new Usuario();

        estudiante.setCodigoUniversitario(
                codigoUniversitario
        );

        estudiante.setDni(dni);
        estudiante.setNombres(nombres[numero - 1]);
        estudiante.setApellidos(apellidos[numero - 1]);

        estudiante.setCorreo(
                codigoUniversitario.toLowerCase(Locale.ROOT)
                        + "@simulado.example"
        );

        estudiante.setRolUsuario(
                RolUsuario.ESTUDIANTE
        );

        estudiante.setActivo(true);
        estudiante.setFechaCreacion(ahora);
        estudiante.setUsuarioCreacion(administrador);

        return usuarioRepository.save(estudiante);
    }

    // ==============================================
    // GENERAR DNI SIMULADO
    // ==============================================

    private String generarDni(int numero) {

        return String.format(
                Locale.ROOT,
                "6%03d%04d",
                runId,
                numero
        );
    }

    // ==============================================
    // ASOCIAR ESTUDIANTE A RESERVA
    // ==============================================

    private void asociarEstudiante(
            Reserva reserva,
            Usuario usuario,
            RolEnReserva rol,
            LocalDateTime ahora,
            Usuario administrador) {

        ReservaUsuario integrante =
                new ReservaUsuario();

        integrante.setReserva(reserva);
        integrante.setUsuario(usuario);
        integrante.setRolEnReserva(rol);
        integrante.setActivo(true);
        integrante.setFechaCreacion(ahora);
        integrante.setUsuarioCreacion(administrador);

        reservaUsuarioRepository.save(integrante);
    }
}
