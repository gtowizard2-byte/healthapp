package com.akshar.healthapp

class TestApp : HealthApp() {
    override fun onCreate() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(this)
        super.onCreate()
    }
}
