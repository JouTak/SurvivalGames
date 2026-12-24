package ru.joutak.sg.util

import org.bukkit.scheduler.BukkitRunnable

class LimitedRunnable(private val runnable: Runnable, private var count: Int) : BukkitRunnable() {
    override fun run() {
        if (count-- > 0) {
            runnable.run()
        } else {
            cancel()
        }
    }
}