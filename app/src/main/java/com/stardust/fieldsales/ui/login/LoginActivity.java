package com.stardust.fieldsales.ui.login;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.stardust.fieldsales.R;
import com.stardust.fieldsales.data.local.SessionManager;
import com.stardust.fieldsales.data.remote.FirebaseRepository;
import com.stardust.fieldsales.databinding.ActivityLoginBinding;
import com.stardust.fieldsales.ui.manager.ManagerDashboardActivity;
import com.stardust.fieldsales.ui.rep.RepHomeActivity;
import com.stardust.fieldsales.util.UiUtil;

/**
 * Single login entry point for both Field Sales Reps and Managers.
 *
 * <p>If a valid session already exists locally, this activity routes straight to the user's
 * role screen without requiring network connectivity—allowing Reps to open the app offline.
 */
public class LoginActivity extends AppCompatActivity {

    private ActivityLoginBinding binding;
    private SessionManager session;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());

        session = new SessionManager(this);
        if (hasActiveSession()) {
            routeByRole(session.getRole());
            return;
        }

        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        UiUtil.applySystemBarInsets(binding.loginRoot);

        binding.btnSignIn.setOnClickListener(v -> attemptLogin(
                textOf(binding.etEmail),
                textOf(binding.etPassword)
        ));

        binding.btnDemoRep.setOnClickListener(v -> {
            String email = getString(R.string.demo_rep_email);
            String pass = getString(R.string.demo_rep_password);
            binding.etEmail.setText(email);
            binding.etPassword.setText(pass);
            attemptLogin(email, pass);
        });

        binding.btnDemoManager.setOnClickListener(v -> {
            String email = getString(R.string.demo_manager_email);
            String pass = getString(R.string.demo_manager_password);
            binding.etEmail.setText(email);
            binding.etPassword.setText(pass);
            attemptLogin(email, pass);
        });
    }

    private boolean hasActiveSession() {
        if (!session.isLoggedIn()) {
            return false;
        }
        if (!FirebaseRepository.isFirebaseConfigured(this)
                || FirebaseAuth.getInstance().getCurrentUser() == null) {
            return false;
        }
        return !session.isRep() || session.isInitialSyncDone();
    }

    private void attemptLogin(String email, String password) {
        binding.tvError.setVisibility(View.GONE);

        if (email.isEmpty() || password.isEmpty()) {
            showError("Please enter both email and password.");
            return;
        }

        setLoading(true, "Signing in and syncing initial data...");
        FirebaseRepository.loginAndBootstrap(this, email, password,
                new FirebaseRepository.Callback<FirebaseRepository.LoginResult>() {
                    @Override
                    public void onSuccess(FirebaseRepository.LoginResult result) {
                        if (isFinishing() || isDestroyed()) return;
                        setLoading(false, "");
                        routeByRole(result.role);
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        setLoading(false, "");
                        showError(message);
                    }
                });
    }

    private void routeByRole(String role) {
        Intent intent;
        if (SessionManager.ROLE_MANAGER.equalsIgnoreCase(role)) {
            intent = new Intent(this, ManagerDashboardActivity.class);
        } else {
            intent = new Intent(this, RepHomeActivity.class);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void setLoading(boolean loading, String statusText) {
        binding.btnSignIn.setEnabled(!loading);
        binding.btnDemoRep.setEnabled(!loading);
        binding.btnDemoManager.setEnabled(!loading);
        binding.loadingRow.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.tvStatus.setText(statusText);
    }

    private void showError(String message) {
        binding.tvError.setText(message);
        binding.tvError.setVisibility(View.VISIBLE);
    }

    private static String textOf(android.widget.EditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }
}
