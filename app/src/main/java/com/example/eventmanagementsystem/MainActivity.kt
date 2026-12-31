package com.example.eventmanagementsystem

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.eventmanagementsystem.data.local.dao.UserDao
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import com.example.eventmanagementsystem.ui.auth.LoginActivity
import com.example.eventmanagementsystem.ui.theme.EventManagementSystemTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

const val EXTRA_USER_ID = "USER_ID"
private const val INVALID_USER_ID = 0L

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var userDao: UserDao

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val userId = intent.getLongExtra(EXTRA_USER_ID, INVALID_USER_ID)
        if (userId == INVALID_USER_ID) {
            returnToLogin()
            return
        }

        lifecycleScope.launch {
            val user = userDao.getUserById(userId)
            if (user == null || user.role !in setOf(UserRoles.ADMIN, UserRoles.PARTICIPANT)) {
                returnToLogin()
                return@launch
            }
            setContent {
                EventManagementSystemTheme {
                    RoleDashboard(
                        fullName = user.fullName,
                        role = user.role,
                        onSignOut = ::returnToLogin
                    )
                }
            }
        }
    }

    private fun returnToLogin() {
        startActivity(
            Intent(this, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
        )
        finish()
    }
}

@Composable
private fun RoleDashboard(fullName: String, role: String, onSignOut: () -> Unit) {
    val isAdministrator = role == UserRoles.ADMIN
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = if (isAdministrator) "Administrator dashboard" else "Participant dashboard",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = "Welcome, $fullName")
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onSignOut) {
                Text("Sign out")
            }
        }
    }
}