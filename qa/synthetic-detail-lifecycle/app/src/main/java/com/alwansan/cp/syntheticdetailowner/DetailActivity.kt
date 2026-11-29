package com.alwansan.cp.syntheticdetailowner

import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.Observer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text

// Synthetic stamps are a QA contract, NOT fields inferred to exist in the original owner.
data class Stamp(val root: String, val generation: Long)
data class Model(val stamp: Stamp, val title: String)
data class Episode(val id: String, val parent: String)
data class Episodes(val stamp: Stamp, val rows: List<Episode>)
enum class Phase { WAITING, OBSERVED, EMPTY, UNAVAILABLE }
data class Render(val phase: Phase, val title: String = "", val count: Int = 0)

interface PassiveOwner {
    val model: LiveData<Model?>
    val episodes: LiveData<Episodes?>
}
class SyntheticOwner : PassiveOwner {
    private val m = MutableLiveData<Model?>()
    private val e = MutableLiveData<Episodes?>()
    override val model: LiveData<Model?> get() = m
    override val episodes: LiveData<Episodes?> get() = e
    fun emitModel(value: Model?) { m.value = value }
    fun emitEpisodes(value: Episodes?) { e.value = value?.copy(rows = value.rows.toList()) }
}

// View-only subscription. No loader, refresh, command, storage, transport or request API.
// Main-thread observation and exact route stamp; stale/mixed owner publications fail closed.
private class DetailBinding(
    private val life: LifecycleOwner, private val owner: PassiveOwner, private val route: Stamp,
    sink: (Render) -> Unit
) : DefaultLifecycleObserver {
    private var output: ((Render) -> Unit)? = sink
    private var previous: Render? = null
    private val modelObserver = Observer<Model?> { publish() }
    private val episodeObserver = Observer<Episodes?> { publish() }
    init {
        check(Looper.myLooper() == Looper.getMainLooper())
        check(life.lifecycle.currentState != Lifecycle.State.DESTROYED)
        life.lifecycle.addObserver(this)
        owner.model.observe(life, modelObserver)
        owner.episodes.observe(life, episodeObserver)
    }
    private fun project(): Render {
        val m = owner.model.value
        val e = owner.episodes.value
        if (m == null || e == null || m.stamp != route || e.stamp != route)
            return Render(Phase.WAITING)
        if (m.title.length > 256 || m.title.isBlank() || e.rows.size > 24 ||
            e.rows.any { it.id.isBlank() || it.id.length > 512 || it.parent != route.root } ||
            e.rows.map { it.id }.toSet().size != e.rows.size)
            return Render(Phase.UNAVAILABLE)
        return Render(if (e.rows.isEmpty()) Phase.EMPTY else Phase.OBSERVED, m.title, e.rows.size)
    }
    private fun publish() {
        check(Looper.myLooper() == Looper.getMainLooper())
        val sink = output ?: return
        if (!life.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        // Sample both latest values on the main thread, rather than cached callback order.
        val next = project()
        if (next != previous) { previous = next; sink(next) }
    }
    override fun onStart(owner: LifecycleOwner) { publish() }
    override fun onDestroy(owner: LifecycleOwner) {
        output = null
        previous = null
        this.owner.model.removeObserver(modelObserver)
        this.owner.episodes.removeObserver(episodeObserver)
        life.lifecycle.removeObserver(this)
    }
}

class DetailActivity : FragmentActivity() {
    val source = SyntheticOwner()
    // Test-only sanitized render witness: no route IDs or raw episode rows.
    val renders = mutableListOf<Render>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(FrameLayout(this).apply { id = CONTAINER })
        if (savedInstanceState == null) open(Stamp("01", 1))
    }
    fun open(stamp: Stamp) {
        supportFragmentManager.beginTransaction()
            .replace(CONTAINER, DetailFragment().apply {
                arguments = Bundle().apply { putString("root", stamp.root); putLong("generation", stamp.generation) }
            }, "detail").commitNow()
    }
    fun detail() = supportFragmentManager.findFragmentByTag("detail") as DetailFragment
    companion object { private const val CONTAINER = 0x123456 }
}

class DetailFragment : Fragment() {
    private var render by mutableStateOf(Render(Phase.WAITING))
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        render = Render(Phase.WAITING)
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MaterialTheme {
                    Column {
                        Text(render.phase.name, Modifier.testTag("detail-phase"))
                        Text(render.title, Modifier.testTag("detail-title"))
                        Text(render.count.toString(), Modifier.testTag("detail-count"))
                    }
                }
            }
        }
    }
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val a = requireActivity() as DetailActivity
        val stamp = Stamp(requireArguments().getString("root")!!, requireArguments().getLong("generation"))
        DetailBinding(viewLifecycleOwner, a.source, stamp) {
            render = it
            a.renders.add(it)
        }
    }
}
