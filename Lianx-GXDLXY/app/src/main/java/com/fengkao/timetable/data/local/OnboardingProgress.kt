package com.fengkao.timetable.data.local

enum class OnboardingStep {
    Import, Agenda, Done;

    companion object {
        fun current(saved: OnboardingStep?, hasSchedule: Boolean, demo: Boolean): OnboardingStep =
            saved ?: if (hasSchedule && !demo) Agenda else Import
    }
}

enum class OnboardingTip { Tools, Widgets }
