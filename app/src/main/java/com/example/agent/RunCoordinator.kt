package com.example.agent

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The checker and the instruction runner have separate jobs and separate STOPs, and only one may run.
 * It has no access to the queue, so stopping cannot change it.
 */
class RunCoordinator(private val scope: CoroutineScope) {
    private var checker: Job? = null
    private var instruction: Job? = null

    val checkerRunning get() = checker?.isActive == true
    val instructionRunning get() = instruction?.isActive == true

    fun startChecker(block: suspend CoroutineScope.() -> Unit): Boolean {
        if (checkerRunning || instructionRunning) return false
        checker = scope.launch(block = block)
        return true
    }

    /** Refused, never silently replacing a running checker batch. */
    fun startInstruction(block: suspend CoroutineScope.() -> Unit): Boolean {
        if (checkerRunning || instructionRunning) return false
        instruction = scope.launch(block = block)
        return true
    }

    fun stopChecker() { checker?.cancel() }
    fun stopInstruction() { instruction?.cancel() }
}
