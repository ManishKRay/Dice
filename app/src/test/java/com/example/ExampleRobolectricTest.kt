package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.DiceScriptEngine
import com.example.engine.ProvablyFairEngine
import com.example.engine.ScriptExecutionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches DiceBot`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("DiceBot", appName)
    }

    @Test
    fun `provably fair roll is deterministic and in range`() {
        val r1 = ProvablyFairEngine.computeRoll("server_seed_abc", "client_seed_123", 1L)
        val r2 = ProvablyFairEngine.computeRoll("server_seed_abc", "client_seed_123", 1L)
        assertEquals(r1.roll, r2.roll, 0.0001)
        assertEquals(r1.hmacHex, r2.hmacHex)
        assertTrue(r1.roll in 0.0..100.0)
    }

    @Test
    fun `script engine executes martingale progression safely`() {
        val script = """
            chance = 49.5
            basebet = 0.01
            nextbet = basebet
            function dobet()
              if win then
                nextbet = basebet
              else
                nextbet = previousbet * 2
              end
            end
        """.trimIndent()
        val state = ScriptExecutionState(balance = 100.0)
        DiceScriptEngine.initialize(script, state)
        assertEquals(0.01, state.nextbet, 0.00001)

        state.previousbet = 0.01
        state.win = false
        DiceScriptEngine.stepDoBet(script, state)
        assertEquals(0.02, state.nextbet, 0.00001)

        state.previousbet = 0.02
        state.win = true
        DiceScriptEngine.stepDoBet(script, state)
        assertEquals(0.01, state.nextbet, 0.00001)
    }
}
