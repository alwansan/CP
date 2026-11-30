package com.alwansan.cinemana.composelab

import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** New regression of the production binding-scope primitive, not a replay of
 * Downloads fixture data. No service, account, file or download is opened. */
@RunWith(AndroidJUnit4::class)
class OwnerReadBindingScopeTest {
    @get:Rule val rule=createComposeRule()
    private data class Scope(val foreground:Boolean,val context:Any,val reconnect:Int,val presentation:Boolean,val groups:Boolean)
    private data class Draw(val scope:Scope,val client:Int?,val view:Int)
    @Test fun retiredBindingCannotSupplyRememberedClientOrSubtree() {
        val first=Scope(true,Any(),0,true,false)
        val scope=mutableStateOf(first)
        val metadata=mutableStateOf(0)
        var serial=0
        var viewSerial=0
        val opens=mutableListOf<Int>()
        val closes=mutableListOf<Int>()
        val draws=mutableListOf<Draw>()
        rule.setContent {
            val s=scope.value
            OwnerReadBindingScope(s.foreground,s.context,s.reconnect,s.presentation,s.groups,
                connect={ (++serial).also { opens.add(it) } },
                disconnect={ closes.add(it) }) { client ->
                val view=remember { ++viewSerial }
                val revision=metadata.value
                SideEffect { draws.add(Draw(s,client,view)) }
                Text("binding=$client view=$view revision=$revision")
            }
        }
        fun inspect(expected:Scope,client:Int?,view:Int,opened:Int,closed:Int) {
            rule.waitForIdle()
            rule.runOnIdle {
                assertEquals(expected,draws.last().scope)
                assertEquals(client,draws.last().client)
                assertEquals(view,draws.last().view)
                assertEquals((1..opened).toList(),opens)
                assertEquals((1..closed).toList(),closes)
            }
        }
        inspect(first,1,1,1,0)
        rule.runOnIdle { metadata.value++ }
        inspect(first,1,1,1,0)
        var next=first.copy(foreground=false)
        rule.runOnIdle { scope.value=next }
        inspect(next,null,2,1,1)
        next=next.copy(foreground=true)
        rule.runOnIdle { scope.value=next }
        inspect(next,2,3,2,1)
        next=next.copy(reconnect=1)
        rule.runOnIdle { scope.value=next }
        inspect(next,3,4,3,2)
        next=next.copy(context=Any())
        rule.runOnIdle { scope.value=next }
        inspect(next,4,5,4,3)
        next=next.copy(presentation=false)
        rule.runOnIdle { scope.value=next }
        inspect(next,5,6,5,4)
        next=next.copy(groups=true)
        rule.runOnIdle { scope.value=next }
        inspect(next,6,7,6,5)
        next=next.copy(foreground=false)
        rule.runOnIdle { scope.value=next }
        inspect(next,null,8,6,6)
        rule.runOnIdle {
            val scopes=draws.groupBy { it.view }
            assertEquals((1..8).toList(),scopes.keys.sorted())
            val expectedClients=mapOf(1 to 1,2 to null,3 to 2,4 to 3,5 to 4,6 to 5,7 to 6,8 to null)
            scopes.forEach { (view,values) ->
                assertTrue("retired client appeared in new subtree $view",
                    values.all { it.client==null||it.client==expectedClients[view] })
            }
        }
    }
}
