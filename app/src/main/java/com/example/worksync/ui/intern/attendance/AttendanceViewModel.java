package com.example.worksync.ui.intern.attendance;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.worksync.data.model.AttendanceRecord;
import com.example.worksync.data.model.Resource;
import com.example.worksync.data.repository.AttendanceRepository;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.ListenerRegistration;
import java.util.List;

public class AttendanceViewModel extends AndroidViewModel {

    private final AttendanceRepository repository;
    private final MutableLiveData<Resource<AttendanceRecord>> todayAttendanceState = new MutableLiveData<>();
    private final MutableLiveData<Resource<List<AttendanceRecord>>> historyState = new MutableLiveData<>();
    private final MutableLiveData<Resource<AttendanceRecord>> correctionState = new MutableLiveData<>();

    private ListenerRegistration todayAttendanceListener;

    public AttendanceViewModel(@NonNull Application application) {
        super(application);
        this.repository = new AttendanceRepository();
    }

    public LiveData<Resource<AttendanceRecord>> getTodayAttendanceState() {
        return todayAttendanceState;
    }

    public LiveData<Resource<List<AttendanceRecord>>> getHistoryState() {
        return historyState;
    }

    public LiveData<Resource<AttendanceRecord>> getCorrectionState() {
        return correctionState;
    }

    public void loadTodayAttendance(@NonNull String internId) {
        todayAttendanceState.setValue(Resource.loading());
        repository.getTodayAttendance(internId, new AttendanceRepository.AttendanceCallback<AttendanceRecord>() {
            @Override
            public void onSuccess(AttendanceRecord data) {
                if (data == null) {
                    todayAttendanceState.setValue(Resource.empty());
                } else {
                    todayAttendanceState.setValue(Resource.success(data));
                }
            }

            @Override
            public void onError(String errorMessage) {
                todayAttendanceState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void startListeningToTodayAttendance(@NonNull String internId) {
        if (todayAttendanceListener != null) {
            todayAttendanceListener.remove();
        }
        todayAttendanceListener = repository.listenToTodayAttendance(internId,
                new AttendanceRepository.AttendanceCallback<AttendanceRecord>() {
                    @Override
                    public void onSuccess(AttendanceRecord data) {
                        if (data == null) {
                            todayAttendanceState.setValue(Resource.empty());
                        } else {
                            todayAttendanceState.setValue(Resource.success(data));
                        }
                    }

                    @Override
                    public void onError(String errorMessage) {
                        todayAttendanceState.setValue(Resource.error(errorMessage));
                    }
                });
    }

    public void loadHistory(@NonNull String internId) {
        historyState.setValue(Resource.loading());
        repository.getInternAttendanceHistory(internId, new AttendanceRepository.AttendanceCallback<List<AttendanceRecord>>() {
            @Override
            public void onSuccess(List<AttendanceRecord> data) {
                if (data == null || data.isEmpty()) {
                    historyState.setValue(Resource.empty());
                } else {
                    historyState.setValue(Resource.success(data));
                }
            }

            @Override
            public void onError(String errorMessage) {
                historyState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void submitCorrection(@NonNull String attendanceId,
                                 @NonNull Timestamp checkIn,
                                 @NonNull Timestamp checkOut,
                                 @NonNull String reason,
                                 @NonNull String adminUid) {
        correctionState.setValue(Resource.loading());
        repository.correctAttendance(attendanceId, checkIn, checkOut, reason, adminUid,
                new AttendanceRepository.AttendanceCallback<AttendanceRecord>() {
                    @Override
                    public void onSuccess(AttendanceRecord data) {
                        correctionState.setValue(Resource.success(data));
                    }

                    @Override
                    public void onError(String errorMessage) {
                        correctionState.setValue(Resource.error(errorMessage));
                    }
                });
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        if (todayAttendanceListener != null) {
            todayAttendanceListener.remove();
            todayAttendanceListener = null;
        }
    }
}
