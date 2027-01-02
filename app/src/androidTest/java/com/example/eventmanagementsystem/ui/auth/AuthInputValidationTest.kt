package com.example.eventmanagementsystem.ui.auth

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.hasErrorText
import androidx.test.espresso.matcher.ViewMatchers.withId
import com.example.eventmanagementsystem.R
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AuthInputValidationTest {
    @Test
    fun loginRejectsEmptyEmailAndPassword() {
        val scenario = ActivityScenario.launch(LoginActivity::class.java)
        try {
            onView(withId(R.id.btnLogin)).perform(click())
            onView(withId(R.id.etEmail)).check(matches(hasErrorText("Email is required")))

            onView(withId(R.id.etEmail))
                .perform(replaceText("person@example.test"), closeSoftKeyboard())
            onView(withId(R.id.btnLogin)).perform(click())
            onView(withId(R.id.etPassword))
                .check(matches(hasErrorText("Password is required")))
        } finally {
            scenario.close()
        }
    }

    @Test
    fun signupRejectsEmptyNameAndInvalidEmail() {
        val scenario = ActivityScenario.launch(SignupActivity::class.java)
        try {
            onView(withId(R.id.btnSignup)).perform(click())
            onView(withId(R.id.etFullName))
                .check(matches(hasErrorText("Full name is required")))

            onView(withId(R.id.etFullName))
                .perform(replaceText("Test Participant"), closeSoftKeyboard())
            onView(withId(R.id.etEmail)).perform(replaceText("not-an-email"), closeSoftKeyboard())
            onView(withId(R.id.btnSignup)).perform(click())
            onView(withId(R.id.etEmail))
                .check(matches(hasErrorText("Enter a valid email address")))
        } finally {
            scenario.close()
        }
    }
}
