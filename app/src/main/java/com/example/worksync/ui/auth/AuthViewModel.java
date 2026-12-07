package com.example.worksync.ui.auth;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.worksync.data.model.Resource;
import com.example.worksync.data.model.User;
import com.example.worksync.data.repository.AuthRepository;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class AuthViewModel extends AndroidViewModel {

    private final AuthRepository authRepository;
    private final MutableLiveData<Resource<User>> authState = new MutableLiveData<>();

    public AuthViewModel(@NonNull Application application) {
        super(application);
        this.authRepository = new AuthRepository(application.getApplicationContext());
    }

    public LiveData<Resource<User>> getAuthState() {
        return authState;
    }

    public void checkExistingSession() {
        if (!authRepository.isUserLoggedIn()) {
            authState.setValue(Resource.empty());
            return;
        }

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            authRepository.signOut();
            authState.setValue(Resource.empty());
            return;
        }

        authState.setValue(Resource.loading());
        authRepository.verifyAndProvisionUser(currentUser, new AuthRepository.AuthCallback() {
            @Override
            public void onSuccess(User user) {
                authState.setValue(Resource.success(user));
            }

            @Override
            public void onError(String errorMessage) {
                authState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void signInWithEmailAndPassword(String username,
                                           @NonNull String email,
                                           @NonNull String password) {
        authState.setValue(Resource.loading());
        authRepository.signInWithEmailAndPassword(username, email, password, new AuthRepository.AuthCallback() {
            @Override
            public void onSuccess(User user) {
                authState.setValue(Resource.success(user));
            }

            @Override
            public void onError(String errorMessage) {
                authState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void sendPasswordReset(@NonNull String email, @NonNull AuthRepository.ResetCallback callback) {
        authRepository.sendPasswordReset(email, callback);
    }

    public void signInWithGoogleIdToken(@NonNull String idToken) {
        signInWithGoogleIdToken(idToken, null);
    }

    public void signInWithGoogleIdToken(@NonNull String idToken, String preferredDisplayName) {
        authState.setValue(Resource.loading());
        authRepository.signInWithGoogleIdToken(idToken, preferredDisplayName, new AuthRepository.AuthCallback() {
            @Override
            public void onSuccess(User user) {
                authState.setValue(Resource.success(user));
            }

            @Override
            public void onError(String errorMessage) {
                authState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void signOut() {
        authRepository.signOut();
        authState.setValue(Resource.empty());
    }
}
