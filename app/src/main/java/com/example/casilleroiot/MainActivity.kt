
package com.example.casilleroiot

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ValueEventListener
import com.google.firebase.database.ktx.database
import com.google.firebase.ktx.Firebase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var database: DatabaseReference

    private lateinit var editTextCorreo: EditText
    private lateinit var editTextPassword: EditText
    private lateinit var textViewEstado: TextView
    private lateinit var textViewDato: TextView
    private lateinit var tvEstado: TextView
    private lateinit var tvLog: TextView

    private lateinit var btnAbrir: Button
    private lateinit var btnGuardarDato: Button
    private lateinit var btnCerrarSesion: Button

    private lateinit var switchPuerta: Switch
    private lateinit var switchLuz: Switch
    private lateinit var switchAutomatico: Switch

    private lateinit var tvLecturaLuz: TextView
    private lateinit var btnLedRojo: Button
    private lateinit var btnLedVerde: Button
    private lateinit var seekUmbral: SeekBar
    private lateinit var tvUmbral: TextView

    private var estadoCasillero = 0
    private var ledRojoEncendido = false
    private var ledVerdeEncendido = false
    private var umbralLuz = 2000

    private val logs = StringBuilder("Sistema iniciado\n")

    private var estadoListener: ValueEventListener? = null
    private var configuracionListener: ValueEventListener? = null
    private var lecturaLuzListener: ValueEventListener? = null

    private val referenciaCasillero: DatabaseReference
        get() = database.child("casillero")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        auth = FirebaseAuth.getInstance()
        database = Firebase.database.reference

        editTextCorreo = findViewById(R.id.editTextCorreo)
        editTextPassword = findViewById(R.id.editTextPassword)

        textViewEstado = findViewById(R.id.textViewEstado)
        textViewDato = findViewById(R.id.textViewDato)
        tvEstado = findViewById(R.id.tvEstado)
        tvLog = findViewById(R.id.tvLog)

        btnAbrir = findViewById(R.id.btnAbrir)
        btnGuardarDato = findViewById(R.id.btnGuardarDato)
        btnCerrarSesion = findViewById(R.id.btnCerrarSesion)

        switchPuerta = findViewById(R.id.switchPuerta)
        switchLuz = findViewById(R.id.switchLuz)
        switchAutomatico = findViewById(R.id.switchAutomatico)

        tvLecturaLuz = findViewById(R.id.tvLecturaLuz)
        btnLedRojo = findViewById(R.id.btnLedRojo)
        btnLedVerde = findViewById(R.id.btnLedVerde)
        seekUmbral = findViewById(R.id.seekUmbral)
        tvUmbral = findViewById(R.id.tvUmbral)

        seekUmbral.max = 4095
        tvLecturaLuz.text = "Iluminación: esperando datos del ESP32"

        findViewById<Button>(R.id.btnRegistrar).setOnClickListener {
            registrarUsuario()
        }

        findViewById<Button>(R.id.btnIniciarSesion).setOnClickListener {
            iniciarSesion()
        }

        btnCerrarSesion.setOnClickListener {
            quitarListeners()
            auth.signOut()
            actualizarControlesUI(false)

            textViewEstado.text = "Sesión: Sin autenticar"
            textViewDato.text = "Sin datos sincronizados"
            tvLecturaLuz.text = "Iluminación: sin sesión"

            Toast.makeText(this, "Sesión cerrada", Toast.LENGTH_SHORT).show()
        }

        btnAbrir.setOnClickListener {
            if (!comprobarSesion()) return@setOnClickListener

            estadoCasillero = if (estadoCasillero == 0) 1 else 0

            actualizarEstadoCasillero()
            guardarDatoNube()

            agregarLog(
                if (estadoCasillero == 1)
                    "Casillero abierto"
                else
                    "Casillero cerrado"
            )
        }

        btnGuardarDato.setOnClickListener {
            if (!comprobarSesion()) return@setOnClickListener

            guardarDatoNube()
            guardarConfiguracion()
        }

        switchPuerta.setOnClickListener {
            guardarConfiguracion()
            agregarLog(
                "Sensor de puerta ${
                    if (switchPuerta.isChecked) "activado" else "desactivado"
                }"
            )
        }

        switchLuz.setOnClickListener {
            guardarConfiguracion()
            agregarLog(
                "Sensor de luz ${
                    if (switchLuz.isChecked) "activado" else "desactivado"
                }"
            )
        }

        switchAutomatico.setOnClickListener {
            actualizarControlesUI(auth.currentUser != null)
            guardarConfiguracion()

            agregarLog(
                "Modo ${
                    if (switchAutomatico.isChecked) "automático" else "manual"
                }"
            )
        }

        btnLedRojo.setOnClickListener {
            if (switchAutomatico.isChecked) {
                Toast.makeText(
                    this,
                    "Activa el modo manual primero",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            ledRojoEncendido = !ledRojoEncendido
            actualizarBotonesLed()
            guardarConfiguracion()

            agregarLog(
                "LED rojo ${
                    if (ledRojoEncendido) "encendido" else "apagado"
                }"
            )
        }

        btnLedVerde.setOnClickListener {
            if (switchAutomatico.isChecked) {
                Toast.makeText(
                    this,
                    "Activa el modo manual primero",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            ledVerdeEncendido = !ledVerdeEncendido
            actualizarBotonesLed()
            guardarConfiguracion()

            agregarLog(
                "LED verde ${
                    if (ledVerdeEncendido) "encendido" else "apagado"
                }"
            )
        }

        seekUmbral.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {

                override fun onProgressChanged(
                    seekBar: SeekBar?,
                    progress: Int,
                    fromUser: Boolean
                ) {
                    if (fromUser) {
                        umbralLuz = progress
                        tvUmbral.text =
                            "Umbral de iluminación: $umbralLuz"
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}

                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    guardarConfiguracion()
                    agregarLog("Umbral cambiado a $umbralLuz")
                }
            }
        )

        actualizarControlesUI(auth.currentUser != null)
        verificarSesionActiva()
        actualizarEstadoCasillero()
        actualizarBotonesLed()
    }

    private fun comprobarSesion(): Boolean {
        if (auth.currentUser == null) {
            Toast.makeText(
                this,
                "Inicia sesión primero",
                Toast.LENGTH_SHORT
            ).show()
            return false
        }

        return true
    }

    private fun verificarSesionActiva() {
        val usuario = auth.currentUser

        if (usuario != null) {
            textViewEstado.text = "Sesión activa: ${usuario.email}"
            actualizarControlesUI(true)
            escucharCasillero()
        } else {
            actualizarControlesUI(false)
        }
    }

    private fun registrarUsuario() {
        val correo = editTextCorreo.text.toString().trim()
        val password = editTextPassword.text.toString().trim()

        if (correo.isBlank() || password.isBlank()) {
            Toast.makeText(
                this,
                "Completa correo y contraseña",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        auth.createUserWithEmailAndPassword(correo, password)
            .addOnCompleteListener(this) { tarea ->
                if (tarea.isSuccessful) {
                    textViewEstado.text =
                        "Sesión activa: ${auth.currentUser?.email}"

                    actualizarControlesUI(true)
                    escucharCasillero()

                    Toast.makeText(
                        this,
                        "Usuario registrado correctamente",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(
                        this,
                        "Error: ${tarea.exception?.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
    }

    private fun iniciarSesion() {
        val correo = editTextCorreo.text.toString().trim()
        val password = editTextPassword.text.toString().trim()

        if (correo.isBlank() || password.isBlank()) {
            Toast.makeText(
                this,
                "Completa correo y contraseña",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        auth.signInWithEmailAndPassword(correo, password)
            .addOnCompleteListener(this) { tarea ->
                if (tarea.isSuccessful) {
                    textViewEstado.text =
                        "Sesión activa: ${auth.currentUser?.email}"

                    actualizarControlesUI(true)
                    escucharCasillero()

                    Toast.makeText(
                        this,
                        "Bienvenido",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(
                        this,
                        "Credenciales incorrectas",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
    }

    private fun escucharCasillero() {
        quitarListeners()

        // ESCUCHAR ESTADO DEL CASILLERO
        estadoListener = object : ValueEventListener {

            override fun onDataChange(snapshot: DataSnapshot) {
                estadoCasillero =
                    snapshot.getValue(Int::class.java) ?: 0

                actualizarEstadoCasillero()

                val texto =
                    if (estadoCasillero == 1) "Abierto" else "Cerrado"

                textViewDato.text = "Casillero compartido: $texto"
            }

            override fun onCancelled(error: DatabaseError) {
                mostrarError(error.message)
            }
        }

        referenciaCasillero.child("estadoCasillero")
            .addValueEventListener(estadoListener!!)

        // ESCUCHAR CONFIGURACION
        configuracionListener = object : ValueEventListener {

            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    guardarConfiguracion()
                    return
                }

                switchPuerta.isChecked =
                    snapshot.child("sensorPuertaActivo")
                        .getValue(Boolean::class.java) ?: true

                switchLuz.isChecked =
                    snapshot.child("sensorLuzActivo")
                        .getValue(Boolean::class.java) ?: true

                switchAutomatico.isChecked =
                    snapshot.child("modoAutomatico")
                        .getValue(Boolean::class.java) ?: true

                ledRojoEncendido =
                    snapshot.child("ledRojo")
                        .getValue(Boolean::class.java) ?: false

                ledVerdeEncendido =
                    snapshot.child("ledVerde")
                        .getValue(Boolean::class.java) ?: false

                umbralLuz =
                    snapshot.child("umbralLuz")
                        .getValue(Int::class.java) ?: 2000

                seekUmbral.progress = umbralLuz
                tvUmbral.text =
                    "Umbral de iluminación: $umbralLuz"

                actualizarBotonesLed()
                actualizarControlesUI(auth.currentUser != null)
            }

            override fun onCancelled(error: DatabaseError) {
                mostrarError(error.message)
            }
        }

        referenciaCasillero.child("configuracion")
            .addValueEventListener(configuracionListener!!)

        // NUEVO: ESCUCHAR LECTURA REAL DEL SENSOR KY-018
        lecturaLuzListener = object : ValueEventListener {

            override fun onDataChange(snapshot: DataSnapshot) {
                if (snapshot.exists()) {
                    val lectura = snapshot.getValue(Int::class.java)

                    if (lectura != null) {
                        tvLecturaLuz.text =
                            "Iluminación actual: $lectura / 4095"
                    }
                } else {
                    tvLecturaLuz.text =
                        "Iluminación: esperando datos del ESP32"
                }
            }

            override fun onCancelled(error: DatabaseError) {
                tvLecturaLuz.text =
                    "Error al leer iluminación: ${error.message}"
            }
        }

        referenciaCasillero.child("lecturaLuz")
            .addValueEventListener(lecturaLuzListener!!)
    }

    private fun quitarListeners() {
        estadoListener?.let {
            referenciaCasillero.child("estadoCasillero")
                .removeEventListener(it)
        }

        configuracionListener?.let {
            referenciaCasillero.child("configuracion")
                .removeEventListener(it)
        }

        lecturaLuzListener?.let {
            referenciaCasillero.child("lecturaLuz")
                .removeEventListener(it)
        }

        estadoListener = null
        configuracionListener = null
        lecturaLuzListener = null
    }

    private fun guardarDatoNube() {
        if (auth.currentUser == null) return

        referenciaCasillero.child("estadoCasillero")
            .setValue(estadoCasillero)
            .addOnFailureListener {
                mostrarError(
                    it.message ?: "Error al guardar estado"
                )
            }
    }

    private fun guardarConfiguracion() {
        if (auth.currentUser == null) return

        val configuracion = mapOf(
            "sensorPuertaActivo" to switchPuerta.isChecked,
            "sensorLuzActivo" to switchLuz.isChecked,
            "modoAutomatico" to switchAutomatico.isChecked,
            "ledRojo" to ledRojoEncendido,
            "ledVerde" to ledVerdeEncendido,
            "umbralLuz" to umbralLuz
        )

        referenciaCasillero.child("configuracion")
            .updateChildren(configuracion)
            .addOnFailureListener {
                mostrarError(
                    it.message ?: "Error al guardar configuración"
                )
            }
    }

    private fun actualizarEstadoCasillero() {
        if (estadoCasillero == 1) {
            tvEstado.text = "ESTADO: ABIERTO"
            tvEstado.setTextColor(
                getColor(android.R.color.holo_red_dark)
            )
            btnAbrir.text = "Cerrar Casillero"
        } else {
            tvEstado.text = "ESTADO: CERRADO"
            tvEstado.setTextColor(
                getColor(android.R.color.holo_green_dark)
            )
            btnAbrir.text = "Abrir Casillero"
        }
    }

    private fun actualizarBotonesLed() {
        btnLedRojo.text =
            if (ledRojoEncendido)
                "Apagar LED rojo"
            else
                "Encender LED rojo"

        btnLedVerde.text =
            if (ledVerdeEncendido)
                "Apagar LED verde"
            else
                "Encender LED verde"
    }

    private fun actualizarControlesUI(autenticado: Boolean) {
        btnAbrir.isEnabled = autenticado
        btnGuardarDato.isEnabled = autenticado
        btnCerrarSesion.isEnabled = autenticado

        switchPuerta.isEnabled = autenticado
        switchLuz.isEnabled = autenticado
        switchAutomatico.isEnabled = autenticado

        seekUmbral.isEnabled = autenticado

        btnLedRojo.isEnabled =
            autenticado && !switchAutomatico.isChecked

        btnLedVerde.isEnabled =
            autenticado && !switchAutomatico.isChecked
    }

    private fun agregarLog(mensaje: String) {
        val hora = SimpleDateFormat(
            "HH:mm:ss",
            Locale.getDefault()
        ).format(Date())

        logs.insert(0, "[$hora] - $mensaje\n")
        tvLog.text = logs.toString()
    }

    private fun mostrarError(mensaje: String) {
        Toast.makeText(
            this,
            mensaje,
            Toast.LENGTH_LONG
        ).show()
    }

    override fun onDestroy() {
        quitarListeners()
        super.onDestroy()
    }
}
