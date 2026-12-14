package com.motly.scl

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class Row(
    val title: String,
    val subtitle: String,
    val art: String?,
    val badge: String,
    val highlight: Boolean = false,
    val round: Boolean = false,
    val onLongClick: (() -> Unit)? = null,
    val onClick: () -> Unit
)

class RowAdapter(private val ctx: Context, private var rows: List<Row> = emptyList()) :
    RecyclerView.Adapter<RowAdapter.VH>() {

    class VH(val root: LinearLayout, val art: ImageView, val title: TextView, val sub: TextView, val badge: TextView) :
        RecyclerView.ViewHolder(root)

    fun submit(list: List<Row>) {
        rows = list
        notifyDataSetChanged()
    }

    private fun ripple(): Drawable? {
        val attrs = intArrayOf(android.R.attr.selectableItemBackground)
        val ta = ctx.obtainStyledAttributes(attrs)
        val d = ta.getDrawable(0)
        ta.recycle()
        return d
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(12), ctx.dp(7), ctx.dp(12), ctx.dp(7))
            isClickable = true
            isFocusable = true
            background = ripple()
        }
        val art = ImageView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ctx.dp(52), ctx.dp(52))
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Theme.SURFACE2)
        }
        root.addView(art)
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(ctx.dp(12), 0, ctx.dp(8), 0)
        }
        val title = label(ctx, "", 15f, Theme.TEXT, true)
        val sub = label(ctx, "", 12.5f, Theme.DIM)
        col.addView(title)
        col.addView(sub)
        root.addView(col)
        val badge = label(ctx, "", 12f, Theme.DIM)
        root.addView(badge)
        return VH(root, art, title, sub, badge)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val r = rows[position]
        holder.title.text = r.title
        holder.sub.text = r.subtitle
        holder.badge.text = r.badge
        holder.title.setTextColor(if (r.highlight) Theme.ACCENT else Theme.TEXT)
        holder.art.clipToOutline = false
        Art.load(r.art, holder.art)
        holder.root.setOnClickListener { r.onClick() }
        holder.root.setOnLongClickListener {
            val a = r.onLongClick
            if (a == null) false else {
                a()
                true
            }
        }
    }

    override fun getItemCount(): Int = rows.size
}

/** RecyclerView-backed list that appends pages as the user reaches the end. */
class PagedList(
    private val act: MainActivity,
    private val empty: String,
    private val pager: (Int) -> List<Row>
) {
    val view = FrameLayout(act)
    private val recycler = RecyclerView(act)
    private val progress = ProgressBar(act)
    private val emptyText = TextView(act)
    private val rows = ArrayList<Row>()
    private val adapter = RowAdapter(act)
    private var page = 0
    private var loading = false
    private var ended = false
    private var started = false

    init {
        recycler.layoutManager = LinearLayoutManager(act)
        recycler.clipToPadding = false
        recycler.setPadding(0, act.dp(4), 0, act.dp(16))
        recycler.overScrollMode = View.OVER_SCROLL_NEVER
        recycler.adapter = adapter
        recycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                if (!rv.canScrollVertically(1)) loadMore()
            }
        })
        view.addView(recycler, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        val p = FrameLayout.LayoutParams(act.dp(34), act.dp(34), Gravity.CENTER)
        progress.visibility = View.GONE
        view.addView(progress, p)

        emptyText.setTextColor(Theme.DIM)
        emptyText.textSize = 14f
        emptyText.gravity = Gravity.CENTER
        emptyText.visibility = View.GONE
        val ep = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        ep.leftMargin = act.dp(24)
        ep.rightMargin = act.dp(24)
        view.addView(emptyText, ep)
    }

    fun start() {
        if (started) return
        started = true
        loadMore()
    }

    fun reload() {
        rows.clear()
        adapter.submit(rows)
        page = 0
        ended = false
        loading = false
        started = true
        emptyText.visibility = View.GONE
        loadMore()
    }

    private fun loadMore() {
        if (loading || ended) return
        loading = true
        if (rows.isEmpty()) progress.visibility = View.VISIBLE
        Thread {
            val got = try {
                pager(page)
            } catch (e: Exception) {
                null
            }
            act.runOnUiThread {
                loading = false
                progress.visibility = View.GONE
                if (got == null) {
                    ended = true
                    if (rows.isEmpty()) {
                        emptyText.text = "مشكلة في الاتصال، جرب تاني"
                        emptyText.visibility = View.VISIBLE
                    }
                } else if (got.isEmpty()) {
                    ended = true
                    if (rows.isEmpty()) {
                        emptyText.text = empty
                        emptyText.visibility = View.VISIBLE
                    }
                } else {
                    rows.addAll(got)
                    page++
                    emptyText.visibility = View.GONE
                    adapter.submit(rows)
                }
            }
        }.start()
    }
}

/** Simple non-paged list body kept for small fixed lists. */
class ListBody(private val act: MainActivity) {
    val view = FrameLayout(act)
    private val recycler = RecyclerView(act)
    private val progress = ProgressBar(act)
    private val emptyText = TextView(act)
    private val adapter = RowAdapter(act)

    init {
        recycler.layoutManager = LinearLayoutManager(act)
        recycler.clipToPadding = false
        recycler.setPadding(0, act.dp(4), 0, act.dp(16))
        recycler.overScrollMode = View.OVER_SCROLL_NEVER
        recycler.adapter = adapter
        view.addView(recycler, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        val p = FrameLayout.LayoutParams(act.dp(34), act.dp(34), Gravity.CENTER)
        progress.visibility = View.GONE
        view.addView(progress, p)

        emptyText.setTextColor(Theme.DIM)
        emptyText.textSize = 14f
        emptyText.gravity = Gravity.CENTER
        emptyText.visibility = View.GONE
        val ep = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        ep.leftMargin = act.dp(24)
        ep.rightMargin = act.dp(24)
        view.addView(emptyText, ep)
    }

    fun loading(on: Boolean) {
        progress.visibility = if (on) View.VISIBLE else View.GONE
        if (on) emptyText.visibility = View.GONE
    }

    fun show(rows: List<Row>, empty: String) {
        loading(false)
        adapter.submit(rows)
        emptyText.text = empty
        emptyText.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
    }
}
