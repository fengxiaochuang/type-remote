package com.atharok.btremote.presentation.viewmodel

import androidx.lifecycle.ViewModel
import com.atharok.btremote.domain.usecases.GyroscopeSensorUseCase
import kotlinx.coroutines.flow.StateFlow

class GyroscopeSensorViewModel(
    private val useCase: GyroscopeSensorUseCase
): ViewModel() {

    fun startListening() {
        useCase.startListening()
    }

    fun stopListening() {
        useCase.stopListening()
    }

    val positions: StateFlow<Triple<Float, Float, Float>> get() = useCase.getPositions()
}
