package com.example.worksync.ui.auth;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.util.Log;
import android.util.Patterns;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.lifecycle.ViewModelProvider;
import com.example.worksync.R;
import com.example.worksync.data.model.Resource;
import com.example.worksync.data.model.User;
import com.example.worksync.data.model.UserRole;
import com.example.worksync.data.repository.AuthRepository;
import com.example.worksync.databinding.ActivityLoginBinding;
import com.example.worksync.ui.admin.AdminMainActivity;
import com.example.worksync.ui.intern.InternMainActivity;
import com.example.worksync.utils.PreferenceManager;
import com.example.worksync.utils.ThemeHelper;
import com.example.worksync.utils.WindowInsetsHelper;
import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.android.material.snackbar.Snackbar;

public class LoginActivity extends AppCompatActivity {

    private static final String TAG = "LoginActivity";

    private ActivityLoginBinding binding;
    private AuthViewModel authViewModel;
    private CredentialManager credentialManager;
    private PreferenceManager preferenceManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applySystemBarInsets(binding.getRoot(), null);

        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);
        credentialManager = CredentialManager.create(this);
        preferenceManager = new PreferenceManager(this);

        initViews();
        observeViewModel();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void initViews() {
        binding.btnToggleLoginTheme.setText(ThemeHelper.getToggleButtonLabel(preferenceManager));
        binding.btnToggleLoginTheme.setOnClickListener(v -> {
            ThemeHelper.toggleDarkMode(preferenceManager);
            binding.btnToggleLoginTheme.setText(ThemeHelper.getToggleButtonLabel(preferenceManager));
        });

        View endIconView = binding.tilPassword.findViewById(com.google.android.material.R.id.text_input_end_icon);
        if (endIconView != null) {
            endIconView.setOnTouchListener((v, event) -> {
                int action = event.getActionMasked();
                int selectionStart = binding.etPassword.getSelectionStart();
                int selectionEnd = binding.etPassword.getSelectionEnd();
                if (action == MotionEvent.ACTION_DOWN) {
                    binding.etPassword.setTransformationMethod(HideReturnsTransformationMethod.getInstance());
                    if (selectionStart >= 0 && selectionEnd >= 0) {
                        binding.etPassword.setSelection(selectionStart, selectionEnd);
                    }
                    return true;
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    binding.etPassword.setTransformationMethod(PasswordTransformationMethod.getInstance());
                    if (selectionStart >= 0 && selectionEnd >= 0) {
                        binding.etPassword.setSelection(selectionStart, selectionEnd);
                    }
                    return true;
                }
                return false;
            });
        }

        binding.btnEmailSignIn.setOnClickListener(v -> attemptEmailPasswordSignIn());
        binding.etPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptEmailPasswordSignIn();
                return true;
            }
            return false;
        });

        binding.tvForgotPassword.setOnClickListener(v -> handleForgotPassword());
        binding.btnGoogleSignIn.setOnClickListener(v -> launchGoogleSignIn());

        binding.tvHelpSupport.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Samiti Digital Team Support")
                .setMessage("Authorized Admin accounts (coo@samiti.org & 08shravanipatil@gmail.com) and Digital Team students can sign in with Email & Password or Continue with Google.")
                .setPositiveButton("OK", null)
                .show());
    }

    private void attemptEmailPasswordSignIn() {
        if (binding.layoutLoading.getVisibility() == View.VISIBLE) {
            return;
        }

        binding.tilUsername.setError(null);
        binding.tilEmail.setError(null);
        binding.tilPassword.setError(null);

        String username = binding.etUsername.getText() != null
                ? binding.etUsername.getText().toString().trim() : "";
        String email = binding.etEmail.getText() != null
                ? binding.etEmail.getText().toString().trim() : "";
        String password = binding.etPassword.getText() != null
                ? binding.etPassword.getText().toString() : "";

        if (username.isEmpty()) {
            binding.tilUsername.setError("Please enter your name or username");
            binding.etUsername.requestFocus();
            return;
        }
        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.setError("Enter a valid email address");
            binding.etEmail.requestFocus();
            return;
        }
        if (password.length() < 6) {
            binding.tilPassword.setError("Password must be at least 6 characters");
            binding.etPassword.requestFocus();
            return;
        }

        authViewModel.signInWithEmailAndPassword(username, email, password);
    }

    private void handleForgotPassword() {
        String email = binding.etEmail.getText() != null
                ? binding.etEmail.getText().toString().trim() : "";
        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.setError("Enter your registered email first");
            binding.etEmail.requestFocus();
            return;
        }
        showLoading(true, "Sending password reset email...");
        authViewModel.sendPasswordReset(email, new AuthRepository.ResetCallback() {
            @Override
            public void onSuccess(String message) {
                showLoading(false, null);
                showErrorDialog("Password Reset Sent", message);
            }

            @Override
            public void onError(String errorMessage) {
                showLoading(false, null);
                showErrorDialog("Reset Failed", errorMessage);
            }
        });
    }

    private void observeViewModel() {
        authViewModel.getAuthState().observe(this, resource -> {
            if (resource == null) return;

            if (resource.isLoading()) {
                showLoading(true, "Verifying credentials & permissions...");
            } else if (resource.isSuccess()) {
                showLoading(false, null);
                User user = resource.getData();
                if (user != null) {
                    navigateToRoleDashboard(user);
                }
            } else if (resource.isError()) {
                showLoading(false, null);
                showErrorDialog("Sign-In Failed", resource.getMessage() != null ? resource.getMessage() : getString(R.string.error_generic));
            } else if (resource.isEmpty()) {
                showLoading(false, null);
            }
        });
    }

    private void launchGoogleSignIn() {
        if (binding.layoutLoading.getVisibility() == View.VISIBLE) {
            return; // Prevent duplicate sign-in requests while one is already processing
        }

        String webClientId = getString(R.string.default_web_client_id);
        if (webClientId.contains("YOUR_FIREBASE_WEB_CLIENT_ID")) {
            showErrorDialog("Configuration Required",
                    "To enable Google Sign-In, please provide your Firebase Web Client ID in res/values/strings.xml or add google-services.json from your Firebase project.");
            return;
        }

        showLoading(true, "Connecting to Google Accounts...");

        GetGoogleIdOption googleIdOption = new GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(false)
                .build();

        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build();

        CancellationSignal cancellationSignal = new CancellationSignal();

        credentialManager.getCredentialAsync(
                this,
                request,
                cancellationSignal,
                ContextCompat.getMainExecutor(this),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse result) {
                        handleCredentialResponse(result);
                    }

                    @Override
                    public void onError(@NonNull GetCredentialException e) {
                        showLoading(false, null);
                        if (e instanceof GetCredentialCancellationException) {
                            Snackbar.make(binding.loginCoordinatorLayout, "Sign-in cancelled.", Snackbar.LENGTH_SHORT).show();
                        } else {
                            Log.e(TAG, "Credential Manager error: " + e.getMessage(), e);
                            String errorMsg = e.getMessage() != null ? e.getMessage() : "Unknown authentication error";
                            if (errorMsg.contains("10:") || errorMsg.contains("DEVELOPER_ERROR")) {
                                showErrorDialog("Google Configuration Required",
                                        "Google Sign-In failed with Developer Error (Code 10).\n\nPlease verify that your SHA-1 certificate fingerprint (4d505dc1b9fdfe372377f3b15e96a1930486b8c8) is registered in the Firebase Console under Project Settings -> Your Android Apps.");
                            } else if (errorMsg.contains("16:") || errorMsg.contains("Cannot find a matching credential")) {
                                showErrorDialog("No Google Account Found",
                                        "No Google account was found on this phone.\n\nIf you are signing in as coo@samiti.org or with an email password, enter your Username, Email & Password above instead.");
                            } else {
                                showErrorDialog("Google Sign-In Failed",
                                        "Google Sign-In error: " + errorMsg + "\n\nTip: For coo@samiti.org (non-Google domain), enter Username, Email & Password above.");
                            }
                        }
                    }
                }
        );
    }

    private void handleCredentialResponse(GetCredentialResponse response) {
        Credential credential = response.getCredential();
        if (credential instanceof CustomCredential) {
            CustomCredential customCredential = (CustomCredential) credential;
            if (GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(customCredential.getType())) {
                try {
                    GoogleIdTokenCredential idTokenCredential = GoogleIdTokenCredential.createFrom(customCredential.getData());
                    String idToken = idTokenCredential.getIdToken();
                    String enteredUsername = binding.etUsername.getText() != null
                            ? binding.etUsername.getText().toString().trim() : "";
                    authViewModel.signInWithGoogleIdToken(idToken, enteredUsername.isEmpty() ? null : enteredUsername);
                } catch (Exception e) {
                    showLoading(false, null);
                    showErrorDialog("Authentication Error", "Failed to parse Google ID Token: " + e.getMessage());
                }
            } else {
                showLoading(false, null);
                showErrorDialog("Authentication Error", "Unexpected credential format returned.");
            }
        } else {
            showLoading(false, null);
            showErrorDialog("Authentication Error", "Unsupported credential type.");
        }
    }

    private void navigateToRoleDashboard(@NonNull User user) {
        UserRole role = user.getUserRole();
        Intent intent;
        if (role == UserRole.ADMIN || role == UserRole.SUPER_ADMIN) {
            intent = new Intent(this, AdminMainActivity.class);
        } else {
            intent = new Intent(this, InternMainActivity.class);
        }
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void showLoading(boolean show, String message) {
        binding.btnGoogleSignIn.setEnabled(!show);
        binding.btnEmailSignIn.setEnabled(!show);
        binding.etUsername.setEnabled(!show);
        binding.etEmail.setEnabled(!show);
        binding.etPassword.setEnabled(!show);
        if (show) {
            binding.layoutLoading.setVisibility(View.VISIBLE);
            if (message != null) {
                binding.tvLoadingMessage.setText(message);
            }
        } else {
            binding.layoutLoading.setVisibility(View.GONE);
        }
    }

    private void showErrorDialog(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("Dismiss", null)
                .show();
    }
}
