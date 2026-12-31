package app.clipseal.trials

import android.app.Application

class TrialsApplication : Application() {
    lateinit var trials: Trials
        private set

    override fun onCreate() {
        super.onCreate()
        trials = Trials(this)
    }
}
