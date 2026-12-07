package com.example.worksync.ui.payroll;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.worksync.data.model.PayrollRecord;
import com.example.worksync.data.model.Resource;
import com.example.worksync.data.repository.PayrollRepository;
import java.util.List;

public class PayrollViewModel extends AndroidViewModel {

    private final PayrollRepository repository;

    private final MutableLiveData<Resource<List<PayrollRecord>>> internPayrollState = new MutableLiveData<>();
    private final MutableLiveData<Resource<List<PayrollRecord>>> adminMonthlyPayrollState = new MutableLiveData<>();
    private final MutableLiveData<Resource<Integer>> generateBatchState = new MutableLiveData<>();
    private final MutableLiveData<Resource<Void>> payrollActionState = new MutableLiveData<>();

    public PayrollViewModel(@NonNull Application application) {
        super(application);
        this.repository = new PayrollRepository();
    }

    public LiveData<Resource<List<PayrollRecord>>> getInternPayrollState() {
        return internPayrollState;
    }

    public LiveData<Resource<List<PayrollRecord>>> getAdminMonthlyPayrollState() {
        return adminMonthlyPayrollState;
    }

    public LiveData<Resource<Integer>> getGenerateBatchState() {
        return generateBatchState;
    }

    public LiveData<Resource<Void>> getPayrollActionState() {
        return payrollActionState;
    }

    public void loadInternPayrollHistory(@NonNull String internId) {
        internPayrollState.setValue(Resource.loading());
        repository.getInternPayrollHistory(internId, new PayrollRepository.PayrollCallback<List<PayrollRecord>>() {
            @Override
            public void onSuccess(List<PayrollRecord> data) {
                if (data == null || data.isEmpty()) {
                    internPayrollState.setValue(Resource.empty());
                } else {
                    internPayrollState.setValue(Resource.success(data));
                }
            }

            @Override
            public void onError(String errorMessage) {
                internPayrollState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void loadMonthlyPayrollForAdmin(int year, int month) {
        adminMonthlyPayrollState.setValue(Resource.loading());
        repository.getMonthlyPayrollForAdmin(year, month, new PayrollRepository.PayrollCallback<List<PayrollRecord>>() {
            @Override
            public void onSuccess(List<PayrollRecord> data) {
                if (data == null || data.isEmpty()) {
                    adminMonthlyPayrollState.setValue(Resource.empty());
                } else {
                    adminMonthlyPayrollState.setValue(Resource.success(data));
                }
            }

            @Override
            public void onError(String errorMessage) {
                adminMonthlyPayrollState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void generateMonthlyPayrollBatch(int year, int month, @NonNull String adminUid) {
        generateBatchState.setValue(Resource.loading());
        repository.generateMonthlyPayrollBatch(year, month, adminUid, new PayrollRepository.PayrollCallback<Integer>() {
            @Override
            public void onSuccess(Integer count) {
                generateBatchState.setValue(Resource.success(count));
                loadMonthlyPayrollForAdmin(year, month);
            }

            @Override
            public void onError(String errorMessage) {
                generateBatchState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void approvePayroll(@NonNull String payrollId, @NonNull String adminUid, int year, int month) {
        payrollActionState.setValue(Resource.loading());
        repository.approvePayroll(payrollId, adminUid, new PayrollRepository.PayrollCallback<Void>() {
            @Override
            public void onSuccess(Void data) {
                payrollActionState.setValue(Resource.success(null));
                loadMonthlyPayrollForAdmin(year, month);
            }

            @Override
            public void onError(String errorMessage) {
                payrollActionState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void recordPayment(@NonNull String payrollId, @NonNull String paymentReference, @NonNull String adminUid, int year, int month) {
        payrollActionState.setValue(Resource.loading());
        repository.recordPayment(payrollId, paymentReference, adminUid, new PayrollRepository.PayrollCallback<Void>() {
            @Override
            public void onSuccess(Void data) {
                payrollActionState.setValue(Resource.success(null));
                loadMonthlyPayrollForAdmin(year, month);
            }

            @Override
            public void onError(String errorMessage) {
                payrollActionState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void applyAdjustment(@NonNull String payrollId, double adjustment, @NonNull String reason, @NonNull String adminUid, int year, int month) {
        payrollActionState.setValue(Resource.loading());
        repository.applyAdjustment(payrollId, adjustment, reason, adminUid, new PayrollRepository.PayrollCallback<Void>() {
            @Override
            public void onSuccess(Void data) {
                payrollActionState.setValue(Resource.success(null));
                loadMonthlyPayrollForAdmin(year, month);
            }

            @Override
            public void onError(String errorMessage) {
                payrollActionState.setValue(Resource.error(errorMessage));
            }
        });
    }

    public void resetActionState() {
        payrollActionState.setValue(null);
    }
}
