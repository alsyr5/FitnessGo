package com.example.fitnessgo.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fitnessgo.FitnessGoApp

/** Builds the same app-container-backed factory without repeating lifecycle plumbing per screen. */
inline fun <reified VM : ViewModel> fitnessGoViewModelFactory(
    crossinline create: CreationExtras.(FitnessGoApp) -> VM
): ViewModelProvider.Factory = viewModelFactory {
    initializer { create(this[APPLICATION_KEY] as FitnessGoApp) }
}
