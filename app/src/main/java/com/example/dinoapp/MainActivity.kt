package com.example.dinoapp

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.lifecycleScope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var etUsuario : EditText
    private lateinit var etPassword : EditText
    private lateinit var btnIniciar : Button

    private lateinit var dbHelper : DatabaseHelper

    //Crear atributos para las credenciales de los proveedores
    private lateinit var auth: FirebaseAuth
    private lateinit var credentialManager: CredentialManager
    private lateinit var btnGoogle : ImageButton
    // Atributo para el boton de GitHub
    private lateinit var btnGithub : ImageButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        val tvCrearCuenta = findViewById<TextView>(R.id.tvCrearCuenta)
        etUsuario = findViewById(R.id.etUsuario)
        etPassword = findViewById(R.id.etPassword)
        btnIniciar = findViewById(R.id.btnIniciar)
        dbHelper = DatabaseHelper(this)

        btnGoogle = findViewById(R.id.btnGoogle)
        btnGithub = findViewById(R.id.btnGithub)
        auth = FirebaseAuth.getInstance()
        credentialManager = CredentialManager.create(this)

        //crear evento para iniciar sesion
        btnIniciar.setOnClickListener {
            iniciarSesion()
        }

        btnGoogle.setOnClickListener {
            iniciarSesionGoogle()
        }

        // Crear evento para iniciar sesion con GitHub
        btnGithub.setOnClickListener {
            iniciarSesionGithub()
        }

        //crear evento para ir a otra pantalla
        tvCrearCuenta.setOnClickListener {
            val intent = Intent(this, RegisterActivity::class.java)
            startActivity(intent)
        }
    }

    //metodo para iniciar sesion
    fun iniciarSesion() {
        val identificador = etUsuario.text.toString().trim()
        val password = etPassword.text.toString().trim()

        if (identificador.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, "Completa todos los campos", Toast.LENGTH_SHORT).show()
            return
        }

        val resultado = dbHelper.iniciarSesion(identificador, password)

        if (resultado) {
            Toast.makeText(this, "Bienvenido :D", Toast.LENGTH_SHORT).show()

            // Si habia una sesion activa en Firebase (Google/GitHub), la cerramos para usar la local
            if (auth.currentUser != null) {
                auth.signOut()
            }

            //Guarda el nombre de usuario
            val nombreReal = dbHelper.obtenerNombreUsuario(identificador) ?: identificador

            // Guardar clave unica de la cuenta para separar sus favoritos
            val claveUsuario = identificador.trim().lowercase()
            val prefs = getSharedPreferences("DinoAppSession", MODE_PRIVATE)
            prefs.edit()
                .putString("ACTIVE_USER_NAME", nombreReal)
                .putString("ACTIVE_USER_KEY", claveUsuario)
                .apply()

            val intent = Intent(this, HomeActivity::class.java).apply {
                putExtra("EXTRA_USER_NAME", nombreReal)
            }
            startActivity(intent)
            finish()

        } else {
            Toast.makeText(this, "Usuario/Correo o contraseña incorrectos", Toast.LENGTH_SHORT).show()
        }
    }

    // Metodo para iniciar sesion con GitHub en Firebase
    private fun iniciarSesionGithub() {
        val provider = OAuthProvider.newBuilder("github.com")

        auth.startActivityForSignInWithProvider(this, provider.build())
            .addOnSuccessListener {
                //Crear variable que guarde la informacion del usuario
                val usuario = auth.currentUser

                val nombreMostrar = usuario?.displayName
                    ?.takeIf { it.isNotBlank() }
                    ?: usuario?.email?.substringBefore("@")
                    ?: "Usuario GitHub"

                Toast.makeText(this, "Bienvenido $nombreMostrar", Toast.LENGTH_SHORT).show()

                // Actualizar la sesion activa en SharedPreferences con la cuenta de GitHub

                // Guardar clave unica de la cuenta para separar sus favoritos
                val claveUsuario = (usuario?.uid ?: usuario?.email ?: nombreMostrar).trim().lowercase()
                val prefs = getSharedPreferences("DinoAppSession", MODE_PRIVATE)
                prefs.edit()
                    .putString("ACTIVE_USER_NAME", nombreMostrar)
                    .putString("ACTIVE_USER_KEY", claveUsuario)
                    .apply()

                val intent = Intent(this, HomeActivity::class.java).apply {
                    putExtra("EXTRA_USER_NAME", nombreMostrar)
                }
                startActivity(intent)
                finish()
            }
            .addOnFailureListener {
                Toast.makeText(this, "Error al iniciar sesion con GitHub", Toast.LENGTH_SHORT).show()
            }
    }

    private fun autenticarFirebase(idToken: String){

        val credencialFirebase = GoogleAuthProvider.getCredential(idToken, null)

        auth.signInWithCredential(credencialFirebase).addOnCompleteListener(this) {

                inicio ->

            //Validar que el inicio de sesion del usuario haya sido correcto
            if(inicio.isSuccessful) {
                //Crear variable que guarde la informacion del usuario
                val usuario = auth.currentUser

                val nombreMostrar = usuario?.displayName
                    ?.takeIf { it.isNotBlank() }
                    ?: usuario?.email?.substringBefore("@")
                    ?: "Usuario Google"

                Toast.makeText(this, "Bienvenido $nombreMostrar", Toast.LENGTH_SHORT).show()

                // Actualizar la sesion activa en SharedPreferences con la cuenta de Google

                // Guardar clave unica de la cuenta para separar sus favoritos
                val claveUsuario = (usuario?.uid ?: usuario?.email ?: nombreMostrar).trim().lowercase()
                val prefs = getSharedPreferences("DinoAppSession", MODE_PRIVATE)
                prefs.edit()
                    .putString("ACTIVE_USER_NAME", nombreMostrar)
                    .putString("ACTIVE_USER_KEY", claveUsuario)
                    .apply()

                val intent = Intent(this, HomeActivity::class.java).apply {
                    putExtra("EXTRA_USER_NAME", nombreMostrar)
                }
                startActivity(intent)
                finish()
            } else {
                Toast.makeText(this, "Error al iniciar con Firebase", Toast.LENGTH_SHORT).show()
            }

        }

    }

    private fun procesarCredenciales(credential: Credential){

        if(credential is CustomCredential && credential.type ==
            GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL){

            try {

                // Crear una variable que permita identificar la credencial del usuario
                val credencialGoogle = GoogleIdTokenCredential.createFrom(
                    credential.data
                )

                autenticarFirebase(credencialGoogle.idToken)

            }catch (e : GoogleIdTokenParsingException){
                Toast.makeText(this, "Credenciales incorrectas", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun iniciarSesionGoogle(){

        val inicioGoogle = GetSignInWithGoogleOption.Builder(
            getString(R.string.default_web_client_id)).build()

        val solicitud = GetCredentialRequest.Builder()
            .addCredentialOption(inicioGoogle)
            .build()

        lifecycleScope.launch {
            try {

                val resultado = credentialManager.getCredential(
                    context = this@MainActivity,
                    request = solicitud
                )

                procesarCredenciales(resultado.credential)

            } catch (e : GetCredentialException) {
                Toast.makeText(this@MainActivity, "Error en las credenciales del usuario", Toast.LENGTH_SHORT).show()
            }

        }

    }

    //Metodo para mantener las sesiones activas
    override fun onStart() {
        super.onStart()

        //Info del usuario actual en Firebase
        val usuarioActual = auth.currentUser

        if(usuarioActual != null) {
            val prefs = getSharedPreferences("DinoAppSession", MODE_PRIVATE)
            val nombreGuardado = prefs.getString("ACTIVE_USER_NAME", null)

            val nombreMostrar = nombreGuardado
                ?: usuarioActual.displayName?.takeIf { it.isNotBlank() }
                ?: usuarioActual.email?.substringBefore("@")
                ?: "Usuario"

            val intent = Intent(this, HomeActivity::class.java).apply {
                putExtra("EXTRA_USER_NAME", nombreMostrar)
            }
            startActivity(intent)
            finish()
        }
    }

}