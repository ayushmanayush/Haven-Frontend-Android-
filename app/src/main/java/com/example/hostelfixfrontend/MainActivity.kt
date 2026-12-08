package com.example.hostelfixfrontend

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.example.hostelfixfrontend.data.api.ApiClient
import com.example.hostelfixfrontend.data.auth.SessionStore
import com.example.hostelfixfrontend.data.repository.HostelRepository
import com.example.hostelfixfrontend.ui.HostelFixRoot
import com.example.hostelfixfrontend.ui.theme.HostelFixFrontendTheme
import com.example.hostelfixfrontend.viewmodel.HostelViewModel
import net.openid.appauth.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val repository by lazy {
        val app = application as HostelFixApplication
        app.repository()
    }
    private val hostelViewModel by viewModels<HostelViewModel> {
        HostelViewModel.Factory(application, repository)
    }
    private var authorizationService: AuthorizationService? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATION_PERMISSION_REQUEST)
        }
        setContent {
            HostelFixFrontendTheme {
                HostelFixRoot(hostelViewModel, onSsoClick = ::startInstitutionSignIn)
            }
        }
    }

    private fun startInstitutionSignIn() {
        if (BuildConfig.OIDC_ISSUER.isBlank() || BuildConfig.OIDC_CLIENT_ID.isBlank()) {
            Toast.makeText(this, "Add your institution's OIDC issuer and client ID in local.properties first.", Toast.LENGTH_LONG).show()
            return
        }
        val issuer = Uri.parse(BuildConfig.OIDC_ISSUER)
        AuthorizationServiceConfiguration.fetchFromIssuer(issuer) { configuration, exception ->
            if (configuration == null || exception != null) {
                runOnUiThread { Toast.makeText(this, "Could not load your institution sign-in settings.", Toast.LENGTH_LONG).show() }
                return@fetchFromIssuer
            }
            val redirect = Uri.parse(BuildConfig.OIDC_REDIRECT_URI)
            val request = AuthorizationRequest.Builder(
                configuration,
                BuildConfig.OIDC_CLIENT_ID,
                ResponseTypeValues.CODE,
                redirect
            ).setScope("openid profile email").build()
            authorizationService = AuthorizationService(this)
            startActivityForResult(authorizationService!!.getAuthorizationRequestIntent(request), OIDC_REQUEST)
        }
    }

    @Deprecated("The AppAuth authorization intent returns through this activity result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != OIDC_REQUEST) return
        val response = AuthorizationResponse.fromIntent(data ?: return)
        val exception = AuthorizationException.fromIntent(data)
        if (response == null || exception != null) {
            Toast.makeText(this, "Institution sign-in was cancelled or could not be completed.", Toast.LENGTH_LONG).show()
            return
        }
        authorizationService?.performTokenRequest(response.createTokenExchangeRequest()) { tokens, tokenException ->
            val accessToken = tokens?.accessToken
            runOnUiThread {
                if (accessToken != null && tokenException == null) hostelViewModel.acceptOidcToken(accessToken)
                else Toast.makeText(this, "Sign-in did not return an access token.", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroy() {
        authorizationService?.dispose()
        super.onDestroy()
    }

    companion object { private const val OIDC_REQUEST = 504; private const val NOTIFICATION_PERMISSION_REQUEST = 505 }
}
