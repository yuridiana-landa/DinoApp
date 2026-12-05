package com.example.dinoapp

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.View
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.credentials.CredentialManager
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.example.dinoapp.modelo.DinoFavorito
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

class FavoritosActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var bottomNavigation: BottomNavigationView

    private lateinit var auth : FirebaseAuth
    private lateinit var credentialManager: CredentialManager

    private lateinit var tvNombre: TextView
    private lateinit var tvEstado: TextView
    private lateinit var gridFavoritos: GridLayout
    private lateinit var dbHelper: DatabaseHelper

    //Atributo que permita el manejo de sensores
    private lateinit var sensorManager : SensorManager

    //Atributo que permite usar el sensor
    private var sensorLuz : Sensor? = null

    // Vista raíz para cambiar el fondo de pantalla
    private lateinit var rootView: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_favoritos)

        // Obtener la vista raíz del layout
        rootView = findViewById(android.R.id.content)

        tvEstado = findViewById(R.id.tvEstado)
        gridFavoritos = findViewById(R.id.gridFavoritos)
        dbHelper = DatabaseHelper(this)

        //Indicara que el sensor ocupara los servicios del sistema
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager

        //Hacer uso del sensor de luz
        sensorLuz = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

        //Verificar si el sensor de luz esta disponible
        if(sensorLuz == null) {
            Toast.makeText(this, "El dispositivo no cuenta con sensor de luz", Toast.LENGTH_SHORT).show()
        }

        tvNombre = findViewById(R.id.tvNombre)
        // Obtener nombre desde SharedPreferences o Intent con respaldo por defecto
        tvNombre.text = obtenerNombreSesion()

        bottomNavigation = findViewById(R.id.bottomNavigation)

        auth = FirebaseAuth.getInstance()
        credentialManager = CredentialManager.create(this)

        menuNavegacion()
        consultarFavoritos()

    }

    //Actualizacion inmediata de la pantalla y registro del sensor
    override fun onResume() {
        super.onResume()
        // Mantener el nombre del usuario visible al regresar o reanudar la actividad
        tvNombre.text = obtenerNombreSesion()
        consultarFavoritos()

        // Registrar el listener del sensor de luz
        sensorLuz?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    // Desregistrar el sensor para ahorrar bateria cuando la pantalla no este activa
    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    // Evento que detecta los cambios en los luxes medidos por el sensor de luz
    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_LIGHT) {
            val lux = event.values[0]
            val cardFavoritos = findViewById<CardView>(R.id.cardFavoritos)
            val contenedorBody = findViewById<LinearLayout>(R.id.contenedorFavoritosBody)
            val tvTituloFav = findViewById<TextView>(R.id.tvTituloFavoritos)
            val imgFondo = findViewById<ImageView>(R.id.imgBackground)

            if (lux < 20) {
                // Modo Oscuro
                rootView.setBackgroundColor(Color.parseColor("#121212"))
                imgFondo?.alpha = 0.35f
                cardFavoritos?.setCardBackgroundColor(Color.parseColor("#1E1E1E"))
                contenedorBody?.setBackgroundColor(Color.parseColor("#1E1E1E"))
                tvNombre.setTextColor(Color.WHITE)
                tvTituloFav?.setTextColor(Color.WHITE)
                tvEstado.setTextColor(Color.WHITE)
                bottomNavigation.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#242B1D"))
                bottomNavigation.itemIconTintList = ColorStateList.valueOf(Color.WHITE)
                bottomNavigation.itemTextColor = ColorStateList.valueOf(Color.WHITE)
            } else {
                // Modo Claro
                rootView.setBackgroundColor(Color.WHITE)
                imgFondo?.alpha = 1.0f
                cardFavoritos?.setCardBackgroundColor(Color.WHITE)
                contenedorBody?.setBackgroundResource(R.drawable.elementcolor)
                tvNombre.setTextColor(Color.parseColor("#5B844E"))
                tvTituloFav?.setTextColor(Color.parseColor("#936235"))
                tvEstado.setTextColor(Color.parseColor("#936235"))
                bottomNavigation.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#c0d592"))
                bottomNavigation.itemIconTintList = ColorStateList.valueOf(Color.parseColor("#5B844E"))
                bottomNavigation.itemTextColor = ColorStateList.valueOf(Color.parseColor("#5B844E"))
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No se requiere implementacion para este caso
    }

    // Recuperar el nombre guardado en sesion o el extra del Intent
    private fun obtenerNombreSesion(): String {
        val prefs = getSharedPreferences("DinoAppSession", MODE_PRIVATE)
        val nombreGuardado = prefs.getString("ACTIVE_USER_NAME", null)
        val nombreIntent = intent.getStringExtra("EXTRA_USER_NAME")
        return nombreGuardado ?: nombreIntent ?: "Usuario"
    }

    private fun menuNavegacion() {

        //Indicar cual es el item seleccionado
        bottomNavigation.selectedItemId = R.id.nav_favoritos

        //Indicar cual es el item al que se va a ir el usuario
        bottomNavigation.setOnItemSelectedListener { item ->
            when(item.itemId) {
                R.id.nav_inicio -> {
                    val intent = Intent(this, HomeActivity::class.java).apply {
                        putExtra("EXTRA_USER_NAME", obtenerNombreSesion())
                    }
                    startActivity(intent)
                    true
                }

                R.id.nav_favoritos -> {
                    true
                }

                R.id.nav_salir -> {
                    cerrarSesionGoogle()
                    true
                }

                else -> false
            }
        }

    }

    //Metodo para cerrar sesion
    private fun cerrarSesionGoogle() {

        // Limpiar el nombre de usuario guardado en sesion al cerrar sesion
        val prefs = getSharedPreferences("DinoAppSession", MODE_PRIVATE)
        prefs.edit().remove("ACTIVE_USER_NAME").apply()

        auth.signOut()

        lifecycleScope.launch {

            try {
                credentialManager.clearCredentialState(
                    androidx.credentials.ClearCredentialStateRequest()
                )
            } catch (e: Exception) {
                Toast.makeText(this@FavoritosActivity, "Error al cerrar sesion", Toast.LENGTH_SHORT).show()
            }

        }

        val intent = Intent(this, MainActivity::class.java)

        //Indicar que se borre toda la info y la app comience desde 0
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK

        startActivity(intent)

    }

    //Metodo para mostrar los libros
    private fun mostrarLibrosFavoritos( favoritos : List<DinoFavorito> ) {

        for (dino in favoritos) {

            val vistaDino = layoutInflater.inflate(
                R.layout.item_libro_favorito,
                gridFavoritos,
                false
            )

            val imagen = vistaDino.findViewById<ImageView>(R.id.imgFavoritoLibro)

            Glide.with(this)
                .load(dino.imagen)
                .placeholder(android.R.drawable.ic_menu_gallery)
                .error(android.R.drawable.ic_dialog_alert)
                .centerCrop()
                .into(imagen)

            vistaDino.setOnClickListener {

                val intent = Intent(this, LibrosActivity::class.java)
                intent.putExtra("EXTRA_DINOSAUR_NAME", dino.nombre)
                startActivity(intent)

            }

            gridFavoritos.addView(vistaDino)

        }

    }

    private fun obtenerClaveSesion(): String {
        val prefs = getSharedPreferences("DinoAppSession", MODE_PRIVATE)
        val claveGuardada = prefs.getString("ACTIVE_USER_KEY", null)
        val nombreGuardado = prefs.getString("ACTIVE_USER_NAME", null)
        return claveGuardada ?: nombreGuardado?.trim()?.lowercase() ?: "invitado"
    }

    //Metodo de consulta de informacion
    private fun consultarFavoritos() {

        val favoritos = dbHelper.obtenerDinoFavorito(obtenerClaveSesion())

        //Eliminar vistas repetidas
        gridFavoritos.removeAllViews()

        if (favoritos.isEmpty()) {
            tvEstado.text = "No tienes Dinosaurios Favoritos, agrega uno!!! :("
            tvEstado.visibility = View.VISIBLE
        } else {
            tvEstado.visibility = View.GONE
            mostrarLibrosFavoritos(favoritos)
        }

    }

}