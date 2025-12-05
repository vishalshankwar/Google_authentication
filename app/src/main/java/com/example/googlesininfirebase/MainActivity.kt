package com.example.googlesininfirebase

import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.example.googlesininfirebase.databinding.ActivityMainBinding
import com.google.android.gms.auth.api.identity.BeginSignInRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.SignInClient
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var auth: FirebaseAuth
    private var oneTapClient: SignInClient? = null
    private lateinit var signInRequest: BeginSignInRequest

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = FirebaseAuth.getInstance()
        oneTapClient = Identity.getSignInClient(this)

        Log.d("GOOGLE_AUTH", "Initializing OneTap Sign-In...")

        signInRequest = BeginSignInRequest.builder()
            .setGoogleIdTokenRequestOptions(
                BeginSignInRequest.GoogleIdTokenRequestOptions.builder()
                    .setSupported(true)
                    .setServerClientId(getString(R.string.client_id))
                    .setFilterByAuthorizedAccounts(false)
                    .build()
            )
            .build()

        binding.btnGoogleSignIn.setOnClickListener {
            Log.d("GOOGLE_AUTH", "Google Sign-In button clicked")
            startGoogleSignIn()
        }

        binding.btnSignOut.setOnClickListener {
            Log.d("GOOGLE_AUTH", "Sign-Out button clicked")
            signOutUser()
        }
    }

    private fun startGoogleSignIn() {
        Log.d("GOOGLE_AUTH", "Starting Google Sign-In...")
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val result = oneTapClient?.beginSignIn(signInRequest)?.await()
                Log.d("GOOGLE_AUTH", "OneTap Sign-In PendingIntent received")
                val intentSenderRequest =
                    IntentSenderRequest.Builder(result!!.pendingIntent).build()
                activityResultLauncher.launch(intentSenderRequest)
            } catch (e: Exception) {
                Log.e("GOOGLE_AUTH", "beginSignIn failed", e)
                Toast.makeText(this@MainActivity, "Sign-in failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val activityResultLauncher: ActivityResultLauncher<IntentSenderRequest> =
        registerForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            Log.d("GOOGLE_AUTH", "Result received from OneTap launcher")

            if (result.resultCode == RESULT_OK) {
                Log.d("GOOGLE_AUTH", "RESULT_OK -> extracting credential")
                try {
                    val credential = oneTapClient!!.getSignInCredentialFromIntent(result.data)
                    val idToken = credential.googleIdToken

                    Log.d("GOOGLE_AUTH", "Google ID Token = $idToken")

                    if (idToken != null) {
                        val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
                        Log.d("GOOGLE_AUTH", "Signing in with Firebase...")

                        auth.signInWithCredential(firebaseCredential)
                            .addOnCompleteListener {
                                if (it.isSuccessful) {
                                    Log.d("GOOGLE_AUTH", "Firebase Sign-In SUCCESS")
                                    Toast.makeText(this, "Sign In Complete", Toast.LENGTH_LONG)
                                        .show()
                                    showUser()
                                } else {
                                    Log.e("GOOGLE_AUTH", "Firebase Sign-In FAILED", it.exception)
                                }
                            }
                    }
                } catch (e: ApiException) {
                    Log.e("GOOGLE_AUTH", "ApiException: extracting credential failed", e)
                }
            } else {
                Log.e("GOOGLE_AUTH", "Result NOT OK")
            }
        }

    private fun signOutUser() {
        Log.d("GOOGLE_AUTH", "Signing out user...")
        auth.signOut()
        Toast.makeText(this, "Signed out", Toast.LENGTH_LONG).show()
        binding.tvName.text = ""
        binding.tvEmail.text = ""
        binding.imgProfile.setImageBitmap(null)
        binding.tvStatus.text = "not verified"
        Log.d("GOOGLE_AUTH", "Sign-out successful")
    }

    override fun onStart() {
        super.onStart()
        Log.d("GOOGLE_AUTH", "onStart - checking user session")
        if (auth.currentUser != null) {
            Log.d("GOOGLE_AUTH", "User already logged in -> showUser()")
            showUser()
        } else {
            Log.d("GOOGLE_AUTH", "No user logged in")
        }
    }

    private fun showUser() {
        val user = auth.currentUser ?: run {
            Log.e("GOOGLE_AUTH", "showUser() -> currentUser NULL")
            return
        }

        Log.d("GOOGLE_AUTH", "User Details:")
        Log.d("GOOGLE_AUTH", "Name = ${user.displayName}")
        Log.d("GOOGLE_AUTH", "Email = ${user.email}")
        Log.d("GOOGLE_AUTH", "Photo = ${user.photoUrl}")
        Log.d("GOOGLE_AUTH", "Verified = ${user.isEmailVerified}")

        binding.tvName.text = user.displayName
        binding.tvEmail.text = user.email
        binding.tvStatus.text =
            if (user.isEmailVerified) "Verified Email" else "Not Verified"

        user.photoUrl?.toString()?.let { url ->
            Executors.newSingleThreadExecutor().execute {
                try {
                    val input = URL(url).openStream()
                    val bitmap = BitmapFactory.decodeStream(input)
                    runOnUiThread {
                        binding.imgProfile.setImageBitmap(bitmap)
                    }
                    Log.d("GOOGLE_AUTH", "Profile image loaded successfully")
                } catch (e: Exception) {
                    Log.e("GOOGLE_AUTH", "Error loading profile image", e)
                }
            }
        }
    }
}
