package com.example.worksync;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.example.worksync.databinding.ActivityMainBinding;

/**
 * Main launcher activity for WorkSync using Java and XML ViewBinding.
 */
public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
    }
}
