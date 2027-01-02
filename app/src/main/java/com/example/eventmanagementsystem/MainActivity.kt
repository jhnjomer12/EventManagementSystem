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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.example.eventmanagementsystem.data.local.dao.UserDao
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import com.example.eventmanagementsystem.data.session.UserSessionStore
import com.example.eventmanagementsystem.ui.auth.LoginActivity
import com.example.eventmanagementsystem.ui.events.EventListActivity
import com.example.eventmanagementsystem.ui.registrations.MyRegistrationsActivity
import com.example.eventmanagementsystem.ui.theme.EventManagementSystemTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val INVALID_USER_ID = 0L

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var userDao: UserDao

    @Inject
    lateinit var userSessionStore: UserSessionStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val userId = userSessionStore.currentUserId()
        if (userId == null || userId == INVALID_USER_ID) {
            returnToLogin()
            return
        }

        lifecycleScope.launch {
            val user = userDao.getUserById(userId)
            if (user == null || user.role !in setOf(UserRoles.ADMIN, UserRoles.PARTICIPANT)) {
                userSessionStore.clear()
                returnToLogin()
                return@launch
            }
            setContent {
                EventManagementSystemTheme {
                    RoleDashboard(
                        fullName = user.fullName,
                        role = user.role,
                        onOpenEvents = {
                            startActivity(
                                Intent(this@MainActivity, EventListActivity::class.java)
                            )
                        },
                        onOpenMyRegistrations = {
                            startActivity(
                                Intent(this@MainActivity, MyRegistrationsActivity::class.java)
                            )
                        },
                        onSignOut = ::returnToLogin
                    )
                }
            }
        }
    }

    private fun returnToLogin() {
        userSessionStore.clear()
        startActivity(
            Intent(this, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
        )
        finish()
    }
}

@Composable
private fun RoleDashboard(
    fullName: String,
    role: String,
    onOpenEvents: () -> Unit,
    onOpenMyRegistrations: () -> Unit,
    onSignOut: () -> Unit
) {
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
                text = stringResource(
                    if (isAdministrator) {
                        R.string.administrator_dashboard
                    } else {
                        R.string.participant_dashboard
                    }
                ),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = stringResource(R.string.welcome_user, fullName))
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onOpenEvents) {
                Text(
                    stringResource(
                        if (isAdministrator) R.string.manage_events else R.string.browse_events
                    )
                )
            }
            if (!isAdministrator) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = onOpenMyRegistrations) {
                    Text(stringResource(R.string.my_registrations))
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = onSignOut) {
                Text(stringResource(R.string.sign_out))
            }
        }
    }
}