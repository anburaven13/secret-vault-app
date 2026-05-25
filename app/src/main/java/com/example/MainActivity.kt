package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import com.example.data.database.AppDatabase
import com.example.data.repository.VaultRepository
import com.example.ui.VaultApp
import com.example.ui.VaultViewModel
import com.example.ui.VaultViewModelFactory
import com.example.ui.theme.MyApplicationTheme

class MainActivity : FragmentActivity() {
    private lateinit var viewModel: VaultViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Initialize Database, Repository, and ViewModel explicitly
        val database = AppDatabase.getDatabase(this)
        val repository = VaultRepository(this, database.vaultDao())
        val factory = VaultViewModelFactory(this, repository)
        viewModel = ViewModelProvider(this, factory)[VaultViewModel::class.java]

        enableEdgeToEdge()
        
        setContent {
            MyApplicationTheme {
                VaultApp(
                    viewModel = viewModel,
                    activity = this
                )
            }
        }
    }
}
