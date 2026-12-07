package com.example.worksync.ui.auth;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import androidx.appcompat.app.AppCompatActivity;
import com.example.worksync.data.model.UserRole;
import com.example.worksync.data.repository.AuthRepository;
import com.example.worksync.databinding.ActivitySplashBinding;
import com.example.worksync.ui.admin.AdminMainActivity;
import com.example.worksync.ui.intern.InternMainActivity;
import com.example.worksync.utils.PreferenceManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

@SuppressLint("CustomSplashScreen")
public class SplashActivity extends AppCompatActivity {

    private ActivitySplashBinding binding;
    private PreferenceManager preferenceManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySplashBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        preferenceManager = new PreferenceManager(this);

        new Handler(Looper.getMainLooper()).postDelayed(this::routeUser, 1200);
    }

    private void routeUser() {
        if (isFinishing() || isDestroyed()) return;

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        boolean isFirebaseAuthed = currentUser != null;
        boolean isLocalSessionValid = preferenceManager.isLoggedIn();

        if (isFirebaseAuthed && isLocalSessionValid) {
            UserRole role = preferenceManager.getUserRole();
            if (role == UserRole.ADMIN || role == UserRole.SUPER_ADMIN) {
                String activeEmail = currentUser.getEmail() != null ? currentUser.getEmail() : preferenceManager.getEmail();
                if (!AuthRepository.isAuthorizedAdminEmail(activeEmail)) {
                    FirebaseAuth.getInstance().signOut();
                    preferenceManager.clearSession();
                    startActivity(new Intent(this, LoginActivity.class));
                } else {
                    startActivity(new Intent(this, AdminMainActivity.class));
                }
            } else {
                startActivity(new Intent(this, InternMainActivity.class));
            }
        } else {
            startActivity(new Intent(this, LoginActivity.class));
        }
        finish();
    }
}
