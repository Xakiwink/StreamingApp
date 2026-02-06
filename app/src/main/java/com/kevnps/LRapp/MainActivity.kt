package com.kevnps.LRapp

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.kevnps.LRapp.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnAdd.setOnClickListener {
            val num1Str = binding.etNum1.text.toString()
            val num2Str = binding.etNum2.text.toString()

            val n1 = num1Str.toDoubleOrNull() ?: 0.0
            val n2 = num2Str.toDoubleOrNull() ?: 0.0

            val sum = n1 + n2
            binding.tvResult.text = "Result: $sum"
        }
    }
}
