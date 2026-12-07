package com.example.worksync.ui.admin.interns;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.worksync.data.model.Department;
import com.example.worksync.data.model.Intern;
import com.example.worksync.data.model.InternStatus;
import com.example.worksync.data.model.Resource;
import com.example.worksync.data.repository.InternRepository;
import java.util.List;

public class InternManagementViewModel extends AndroidViewModel {

    private final InternRepository repository;

    private final MutableLiveData<Resource<List<Intern>>> internListState = new MutableLiveData<>();
    private final MutableLiveData<Resource<String>> generatedIdState = new MutableLiveData<>();
    private final MutableLiveData<Resource<Intern>> saveInternState = new MutableLiveData<>();
    private final MutableLiveData<Resource<List<Department>>> departmentListState = new MutableLiveData<>();
    private final MutableLiveData<Resource<Void>> statusChangeState = new MutableLiveData<>();
    private final MutableLiveData<Resource<Void>> rateChangeState = new MutableLiveData<>();
    private final MutableLiveData<Resource<Void>> deleteInternState = new MutableLiveData<>();

    public InternManagementViewModel(@NonNull Application application) {
        super(application);
        this.repository = new InternRepository();
    }

    public LiveData<Resource<List<Intern>>> getInternListState() {
        return internListState;
    }

    public LiveData<Resource<String>> getGeneratedIdState() {
        return generatedIdState;
    }

    public LiveData<Resource<Intern>> getSaveInternState() {
        return saveInternState;
    }

    public LiveData<Resource<List<Department>>> getDepartmentListState() {
        return departmentListState;
    }

    public LiveData<Resource<Void>> getStatusChangeState() {
        return statusChangeState;
    }

    public LiveData<Resource<Void>> getRateChangeState() {
        return rateChangeState;
    }

    public LiveData<Resource<Void>> getDeleteInternState() {
        return deleteInternState;
    }

    public void loadInterns() {
        internListState.setValue(Resource.loading());
        repository.getAllInterns(new InternRepository.RepositoryCallback<List<Intern>>() {
            @Override
            public void onSuccess(List<Intern> data) {
                if (data == null || data.isEmpty()) {
                    internListState.setValue(Resource.empty());
                } else {
                    internListState.setValue(Resource.success(data));
                }
            }

            @Override
            public void onError(String errorMessage) {
                internListState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void generateEnrollmentId() {
        generatedIdState.setValue(Resource.loading());
        repository.getNextEnrollmentId(new InternRepository.RepositoryCallback<String>() {
            @Override
            public void onSuccess(String data) {
                generatedIdState.setValue(Resource.success(data));
            }

            @Override
            public void onError(String errorMessage) {
                generatedIdState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void loadDepartments() {
        departmentListState.setValue(Resource.loading());
        repository.getDepartments(new InternRepository.RepositoryCallback<List<Department>>() {
            @Override
            public void onSuccess(List<Department> data) {
                departmentListState.setValue(Resource.success(data));
            }

            @Override
            public void onError(String errorMessage) {
                departmentListState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void saveIntern(@NonNull Intern intern, boolean isNew, String adminUid) {
        saveInternState.setValue(Resource.loading());
        repository.saveIntern(intern, isNew, adminUid, new InternRepository.RepositoryCallback<Intern>() {
            @Override
            public void onSuccess(Intern data) {
                saveInternState.setValue(Resource.success(data));
            }

            @Override
            public void onError(String errorMessage) {
                saveInternState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void updateInternStatus(@NonNull String internId, @NonNull InternStatus status, String adminUid, String reason) {
        statusChangeState.setValue(Resource.loading());
        repository.updateInternStatus(internId, status, adminUid, reason, new InternRepository.RepositoryCallback<Void>() {
            @Override
            public void onSuccess(Void data) {
                statusChangeState.setValue(Resource.success(null));
            }

            @Override
            public void onError(String errorMessage) {
                statusChangeState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void updateHourlyRate(@NonNull String internId, double newRate, String adminUid, String reason) {
        rateChangeState.setValue(Resource.loading());
        repository.updateInternHourlyRate(internId, newRate, adminUid, reason, new InternRepository.RepositoryCallback<Void>() {
            @Override
            public void onSuccess(Void data) {
                rateChangeState.setValue(Resource.success(null));
            }

            @Override
            public void onError(String errorMessage) {
                rateChangeState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void deleteIntern(@NonNull String internId, String adminUid) {
        deleteInternState.setValue(Resource.loading());
        repository.deleteIntern(internId, adminUid, new InternRepository.RepositoryCallback<Void>() {
            @Override
            public void onSuccess(Void data) {
                deleteInternState.setValue(Resource.success(null));
            }

            @Override
            public void onError(String errorMessage) {
                deleteInternState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void resetSaveState() {
        saveInternState.setValue(null);
    }
}
