package com.example.worksync.ui.intern.leave;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.worksync.data.model.LeaveRequest;
import com.example.worksync.data.model.LeaveStatus;
import com.example.worksync.data.model.Resource;
import com.example.worksync.data.repository.LeaveRepository;
import com.google.firebase.firestore.ListenerRegistration;
import java.util.List;

public class LeaveViewModel extends AndroidViewModel {

    private final LeaveRepository repository;

    private final MutableLiveData<Resource<List<LeaveRequest>>> internLeavesState = new MutableLiveData<>();
    private final MutableLiveData<Resource<LeaveRequest>> applyLeaveState = new MutableLiveData<>();
    private final MutableLiveData<Resource<Void>> cancelLeaveState = new MutableLiveData<>();
    private final MutableLiveData<Resource<List<LeaveRequest>>> pendingLeavesState = new MutableLiveData<>();
    private final MutableLiveData<Resource<List<LeaveRequest>>> allAdminLeavesState = new MutableLiveData<>();
    private final MutableLiveData<Resource<Void>> reviewLeaveState = new MutableLiveData<>();

    private ListenerRegistration internLeavesListener;
    private ListenerRegistration adminLeavesListener;

    public LeaveViewModel(@NonNull Application application) {
        super(application);
        this.repository = new LeaveRepository();
    }

    public LiveData<Resource<List<LeaveRequest>>> getInternLeavesState() {
        return internLeavesState;
    }

    public LiveData<Resource<LeaveRequest>> getApplyLeaveState() {
        return applyLeaveState;
    }

    public LiveData<Resource<Void>> getCancelLeaveState() {
        return cancelLeaveState;
    }

    public LiveData<Resource<List<LeaveRequest>>> getPendingLeavesState() {
        return pendingLeavesState;
    }

    public LiveData<Resource<List<LeaveRequest>>> getAllAdminLeavesState() {
        return allAdminLeavesState;
    }

    public LiveData<Resource<Void>> getReviewLeaveState() {
        return reviewLeaveState;
    }

    public void startListeningToInternLeaves(@NonNull String internId) {
        if (internLeavesListener != null) {
            internLeavesListener.remove();
        }
        internLeavesState.setValue(Resource.loading());
        internLeavesListener = repository.listenToInternLeaves(internId, new LeaveRepository.LeaveCallback<List<LeaveRequest>>() {
            @Override
            public void onSuccess(List<LeaveRequest> data) {
                internLeavesState.setValue(data == null || data.isEmpty() ? Resource.empty() : Resource.success(data));
            }

            @Override
            public void onError(String errorMessage) {
                internLeavesState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void startListeningToAdminLeaves() {
        if (adminLeavesListener != null) {
            adminLeavesListener.remove();
        }
        allAdminLeavesState.setValue(Resource.loading());
        adminLeavesListener = repository.listenToAllLeavesForAdmin(new LeaveRepository.LeaveCallback<List<LeaveRequest>>() {
            @Override
            public void onSuccess(List<LeaveRequest> data) {
                allAdminLeavesState.setValue(data == null || data.isEmpty() ? Resource.empty() : Resource.success(data));
            }

            @Override
            public void onError(String errorMessage) {
                allAdminLeavesState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void loadInternLeaves(@NonNull String internId) {
        internLeavesState.setValue(Resource.loading());
        repository.getInternLeaves(internId, new LeaveRepository.LeaveCallback<List<LeaveRequest>>() {
            @Override
            public void onSuccess(List<LeaveRequest> data) {
                if (data == null || data.isEmpty()) {
                    internLeavesState.setValue(Resource.empty());
                } else {
                    internLeavesState.setValue(Resource.success(data));
                }
            }

            @Override
            public void onError(String errorMessage) {
                internLeavesState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void applyForLeave(@NonNull LeaveRequest request) {
        applyLeaveState.setValue(Resource.loading());
        repository.applyForLeave(request, new LeaveRepository.LeaveCallback<LeaveRequest>() {
            @Override
            public void onSuccess(LeaveRequest data) {
                applyLeaveState.setValue(Resource.success(data));
            }

            @Override
            public void onError(String errorMessage) {
                applyLeaveState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void cancelLeaveRequest(@NonNull String requestId, @NonNull String internId) {
        cancelLeaveState.setValue(Resource.loading());
        repository.cancelLeaveRequest(requestId, new LeaveRepository.LeaveCallback<Void>() {
            @Override
            public void onSuccess(Void data) {
                cancelLeaveState.setValue(Resource.success(null));
                loadInternLeaves(internId);
            }

            @Override
            public void onError(String errorMessage) {
                cancelLeaveState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void loadPendingLeavesForAdmin() {
        pendingLeavesState.setValue(Resource.loading());
        repository.getPendingLeavesForAdmin(new LeaveRepository.LeaveCallback<List<LeaveRequest>>() {
            @Override
            public void onSuccess(List<LeaveRequest> data) {
                if (data == null || data.isEmpty()) {
                    pendingLeavesState.setValue(Resource.empty());
                } else {
                    pendingLeavesState.setValue(Resource.success(data));
                }
            }

            @Override
            public void onError(String errorMessage) {
                pendingLeavesState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void reviewLeave(@NonNull String requestId, @NonNull LeaveStatus newStatus, String remarks, @NonNull String adminUid) {
        reviewLeaveState.setValue(Resource.loading());
        repository.reviewLeaveRequest(requestId, newStatus, remarks, adminUid, new LeaveRepository.LeaveCallback<Void>() {
            @Override
            public void onSuccess(Void data) {
                reviewLeaveState.setValue(Resource.success(null));
                loadPendingLeavesForAdmin();
            }

            @Override
            public void onError(String errorMessage) {
                reviewLeaveState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void resetApplyState() {
        applyLeaveState.setValue(null);
    }

    public void resetReviewState() {
        reviewLeaveState.setValue(null);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        if (internLeavesListener != null) {
            internLeavesListener.remove();
            internLeavesListener = null;
        }
        if (adminLeavesListener != null) {
            adminLeavesListener.remove();
            adminLeavesListener = null;
        }
    }
}
