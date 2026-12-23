package de.minipc.appdialer.nxt.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startup() = rule.collect(
        packageName = "de.minipc.appdialer.nxt",
        includeInStartupProfile = true,
    ) {
        pressHome()
        startActivityAndWait()
        device.waitForIdle()
        // Release hat keine resource-ids (testTags aus): ueber Tastentext
        for (digit in listOf("2", "7")) {
            device.wait(Until.findObject(By.text(digit)), 3000)?.click()
            device.waitForIdle()
        }
        device.pressBack()
        startActivityAndWait()
    }
}
