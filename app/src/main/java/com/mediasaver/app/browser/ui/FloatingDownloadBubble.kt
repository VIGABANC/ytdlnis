package com.mediasaver.app.browser.ui

import android.content.ClipDescription
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.AttributeSet
import android.util.TypedValue
import android.view.DragEvent
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.google.android.material.color.MaterialColors
import com.mediasaver.app.R

/**
 * Snaptube-style vibrant floating download bubble for the Browser tab.
 *
 * Features:
 * - Draggable anywhere along screen edges with snap-to-edge (left/right)
 * - Three visual states:
 *   - IDLE: Neutral surface/secondary color (60% opacity), subtle breathing pulse
 *   - MEDIA_DETECTED: Vibrant Golden Yellow (#FFCC00, 100% opacity), dark icon (#1A1A1A), bounce effect
 *   - DRAG_HOVER: Slightly enlarged yellow circle (#FFB300) with elevated drop shadow
 * - Top-right red badge indicating detected media count
 * - Haptic feedback on drag start and click
 * - Hide/show on scroll
 */
class FloatingDownloadBubble @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    enum class BubbleState {
        IDLE,
        /** DOM scan session in progress (ScanLifecycleCoordinator SCANNING/SETTLING). */
        SCANNING,
        /** Extractor is resolving detected candidates to full metadata. */
        RESOLVING,
        /** At least one media item detected but not all metadata resolved. */
        MEDIA_DETECTED,
        /** More than one downloadable item on the page. */
        MULTIPLE_MEDIA,
        /** Scan finished and the single detected item is fully resolved. */
        READY,
        /** A download is currently in progress. */
        DOWNLOADING,
        /** Last scan/resolution failed with no media to show. */
        ERROR,
        DRAG_HOVER
    }

    private var currentState = BubbleState.IDLE
    private var mediaCount = 0
    private var isDragging = false
    private var isHidden = false
    private var isResolving = false

    private val resolvingTimeoutRunnable = Runnable {
        isResolving = false
        if (mediaCount > 0) {
            currentState = BubbleState.MEDIA_DETECTED
        } else if (!isDragging) {
            currentState = BubbleState.IDLE
        }
        spinner.visibility = GONE
        ivDownload.visibility = VISIBLE
        invalidate()
        requestLayout()
        updateAccessibilityDescription()
    }

    // Dimensions
    private val idleSize = dpToPx(56)
    private val hoverSize = dpToPx(68)
    private val currentSize: Int get() = if (currentState == BubbleState.DRAG_HOVER) hoverSize else idleSize

    // Margins & system gesture insets
    private val defaultMargin = dpToPx(16)
    private val navBarHeight = dpToPx(56)
    private var insetLeft = 0
    private var insetTop = 0
    private var insetRight = 0
    private var insetBottom = 0

    // Drag tracking
    private var initialX = 0f
    private var initialY = 0f
    private var downX = 0f
    private var downY = 0f
    private var dragThreshold = 0f

    // Views & Paints
    private val ivDownload: ImageView
    private val tvBadge: TextView
    private val spinner: android.widget.ProgressBar
    private lateinit var bubblePaint: Paint

    // Callbacks
    var onDownloadClickListener: (() -> Unit)? = null
    var onLongPressListener: (() -> Unit)? = null
    var onDropListener: ((String) -> Unit)? = null
    var onPositionChangedListener: ((Float, Float) -> Unit)? = null

    private val longPressRunnable = Runnable {
        if (!isDragging) {
            vibrate()
            currentState = BubbleState.DRAG_HOVER
            invalidate()
            requestLayout()
            onLongPressListener?.invoke()
        }
    }

    // Animations
    private var pulseAnimation: android.animation.ValueAnimator? = null
    private var bounceAnimation: android.animation.ValueAnimator? = null

    init {
        setWillNotDraw(false)
        dragThreshold = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

        background = null
        elevation = dpToPx(8).toFloat()
        minimumWidth = idleSize
        minimumHeight = idleSize

        // Download icon - downward arrow
        ivDownload = ImageView(context).apply {
            setImageResource(R.drawable.baseline_download_24)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        addView(ivDownload)

        spinner = android.widget.ProgressBar(context, null, android.R.attr.progressBarStyleSmall).apply {
            visibility = GONE
            isIndeterminate = true
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        addView(spinner)

        // Badge indicator
        tvBadge = TextView(context).apply {
            text = ""
            visibility = GONE
            gravity = Gravity.CENTER
            textSize = 10f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(
                MaterialColors.getColor(
                    context,
                    com.google.android.material.R.attr.colorOnError,
                    Color.WHITE
                )
            )
            accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
            val badgeBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(10).toFloat()
                setColor(
                    MaterialColors.getColor(
                        context,
                        androidx.appcompat.R.attr.colorError,
                        Color.RED
                    )
                )
            }
            background = badgeBg
            setPadding(dpToPx(5), dpToPx(2), dpToPx(5), dpToPx(2))
        }
        addView(tvBadge)

        setupPaints()
        setupDragAndDrop()
        setupWindowInsets()
        startPulseAnimation()
        updateAccessibilityDescription()
    }

    private fun setupWindowInsets() {
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val bars = insets.getInsets(
                androidx.core.view.WindowInsetsCompat.Type.systemBars() or
                    androidx.core.view.WindowInsetsCompat.Type.systemGestures() or
                    androidx.core.view.WindowInsetsCompat.Type.ime()
            )
            insetLeft = bars.left
            insetTop = bars.top
            insetRight = bars.right
            insetBottom = bars.bottom
            insets
        }
    }

    private fun setupDragAndDrop() {
        setOnDragListener { _, dragEvent ->
            when (dragEvent.action) {
                DragEvent.ACTION_DRAG_STARTED -> {
                    val desc = dragEvent.clipDescription
                    desc?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true ||
                        desc?.hasMimeType(ClipDescription.MIMETYPE_TEXT_URILIST) == true
                }
                DragEvent.ACTION_DRAG_ENTERED -> {
                    currentState = BubbleState.DRAG_HOVER
                    invalidate()
                    true
                }
                DragEvent.ACTION_DRAG_EXITED -> {
                    currentState = if (mediaCount > 0) BubbleState.MEDIA_DETECTED else BubbleState.IDLE
                    invalidate()
                    true
                }
                DragEvent.ACTION_DROP -> {
                    vibrate()
                    val clipData = dragEvent.clipData
                    val text = if (clipData != null && clipData.itemCount > 0) {
                        clipData.getItemAt(0).text?.toString() ?: clipData.getItemAt(0).uri?.toString()
                    } else null
                    if (!text.isNullOrBlank()) {
                        onDropListener?.invoke(text)
                    }
                    currentState = if (mediaCount > 0) BubbleState.MEDIA_DETECTED else BubbleState.IDLE
                    invalidate()
                    true
                }
                DragEvent.ACTION_DRAG_ENDED -> {
                    currentState = if (mediaCount > 0) BubbleState.MEDIA_DETECTED else BubbleState.IDLE
                    invalidate()
                    true
                }
                else -> false
            }
        }
    }

    private fun setupPaints() {
        bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_OVER)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = currentSize
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val size = currentSize
        val radius = size / 2f
        val centerX = size / 2f
        val centerY = size / 2f

        when (currentState) {
            BubbleState.IDLE -> {
                bubblePaint.color = MaterialColors.getColor(
                    context,
                    com.google.android.material.R.attr.colorSurfaceVariant,
                    Color.DKGRAY
                )
                bubblePaint.alpha = 153
                ivDownload.setColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
            }

            BubbleState.SCANNING, BubbleState.RESOLVING -> {
                bubblePaint.color = MaterialColors.getColor(
                    context,
                    com.google.android.material.R.attr.colorSurfaceVariant,
                    Color.DKGRAY
                )
                bubblePaint.alpha = 220
                ivDownload.setColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
            }

            BubbleState.MEDIA_DETECTED, BubbleState.MULTIPLE_MEDIA,
            BubbleState.READY, BubbleState.DOWNLOADING -> {
                bubblePaint.color = MaterialColors.getColor(
                    context,
                    androidx.appcompat.R.attr.colorPrimary,
                    Color.YELLOW
                )
                bubblePaint.alpha = 255 // 100% opacity
                val iconColor = MaterialColors.getColor(
                    context,
                    com.google.android.material.R.attr.colorOnPrimary,
                    Color.BLACK
                )
                ivDownload.setColorFilter(iconColor, PorterDuff.Mode.SRC_IN)
            }

            BubbleState.ERROR -> {
                bubblePaint.color = MaterialColors.getColor(
                    context,
                    androidx.appcompat.R.attr.colorError,
                    Color.RED
                )
                bubblePaint.alpha = 255
                val iconColor = MaterialColors.getColor(
                    context,
                    com.google.android.material.R.attr.colorOnError,
                    Color.WHITE
                )
                ivDownload.setColorFilter(iconColor, PorterDuff.Mode.SRC_IN)
            }

            BubbleState.DRAG_HOVER -> {
                bubblePaint.color = MaterialColors.getColor(
                    context,
                    com.google.android.material.R.attr.colorPrimaryContainer,
                    Color.YELLOW
                )
                bubblePaint.alpha = 255 // 100% opacity
                val iconColor = MaterialColors.getColor(
                    context,
                    com.google.android.material.R.attr.colorOnPrimaryContainer,
                    Color.BLACK
                )
                ivDownload.setColorFilter(iconColor, PorterDuff.Mode.SRC_IN)
            }
        }

        canvas.drawCircle(centerX, centerY, radius, bubblePaint)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)

        val size = currentSize

        val iconSize = dpToPx(26)
        val iconMargin = (size - iconSize) / 2
        ivDownload.layout(
            iconMargin, iconMargin,
            iconMargin + iconSize, iconMargin + iconSize
        )
        spinner.layout(
            iconMargin, iconMargin,
            iconMargin + iconSize, iconMargin + iconSize
        )

        if (tvBadge.visibility == VISIBLE) {
            tvBadge.measure(
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            )
            val badgeW = tvBadge.measuredWidth.coerceAtLeast(dpToPx(18))
            val badgeH = tvBadge.measuredHeight.coerceAtLeast(dpToPx(18))
            val badgeRight = size - dpToPx(2)
            val badgeTop = dpToPx(2)
            tvBadge.layout(
                badgeRight - badgeW,
                badgeTop,
                badgeRight,
                badgeTop + badgeH
            )
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                initialX = translationX
                initialY = translationY
                isDragging = false

                postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY

                if (!isDragging && (Math.abs(dx) > dragThreshold || Math.abs(dy) > dragThreshold)) {
                    removeCallbacks(longPressRunnable)
                    isDragging = true
                    // Vibrate only on long press and on drop — do not vibrate on move
                    currentState = BubbleState.DRAG_HOVER
                    invalidate()
                    requestLayout()
                }

                if (isDragging) {
                    translationX = initialX + dx
                    translationY = initialY + dy
                }

                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressRunnable)
                if (!isDragging) {
                    performClick()
                } else {
                    snapToNearestEdge()
                    currentState = if (mediaCount > 0) BubbleState.MEDIA_DETECTED else BubbleState.IDLE
                    invalidate()
                    requestLayout()
                }

                return true
            }
        }

        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        // Vibrate only on long press and drop — no vibrate on click
        onDownloadClickListener?.invoke()
        return super.performClick()
    }

    /**
     * UI-G-03: Show/hide the RESOLVING spinner state with an 8s safety timeout.
     */
    fun setResolving(resolving: Boolean, timeoutMs: Long = RESOLVING_TIMEOUT_MS) {
        removeCallbacks(resolvingTimeoutRunnable)
        isResolving = resolving
        if (resolving && mediaCount == 0 && !isDragging) {
            currentState = BubbleState.RESOLVING
            spinner.visibility = VISIBLE
            ivDownload.visibility = INVISIBLE
            postDelayed(resolvingTimeoutRunnable, timeoutMs)
        } else {
            spinner.visibility = GONE
            ivDownload.visibility = VISIBLE
            if (!isDragging) {
                currentState = if (mediaCount > 0) BubbleState.MEDIA_DETECTED else BubbleState.IDLE
            }
        }
        invalidate()
        requestLayout()
        updateAccessibilityDescription()
    }

    fun getCurrentState(): BubbleState = currentState

    /**
     * Set the media count to display on the badge.
     * Updates the bubble state to MEDIA_DETECTED if count > 0.
     */
    fun setMediaCount(count: Int) {
        val previousCount = mediaCount
        mediaCount = count
        if (count > 0 && !isDragging) {
            currentState = BubbleState.MEDIA_DETECTED
            tvBadge.text = if (count > 99) "99+" else count.toString()
            tvBadge.visibility = VISIBLE
            if (previousCount == 0) {
                startBounceAnimation()
            }
        } else if (count == 0) {
            currentState = if (isResolving) BubbleState.RESOLVING else BubbleState.IDLE
            spinner.visibility = if (isResolving) VISIBLE else GONE
            ivDownload.visibility = if (isResolving) INVISIBLE else VISIBLE
            tvBadge.visibility = GONE
            stopBounceAnimation()
            startPulseAnimation()
        }
        invalidate()
        requestLayout()
        updateAccessibilityDescription()
    }

    /**
     * Explicitly set the bubble state and badge count.
     * SCANNING and RESOLVING show the indeterminate spinner; all other states show
     * the download icon. DRAG_HOVER remains owned by the view's drag handling.
     */
    fun setBubbleState(state: BubbleState, count: Int = 0) {
        currentState = state
        mediaCount = count
        val showSpinner = state == BubbleState.SCANNING || state == BubbleState.RESOLVING
        spinner.visibility = if (showSpinner) VISIBLE else GONE
        ivDownload.visibility = if (showSpinner) INVISIBLE else VISIBLE
        val hasMedia = state == BubbleState.MEDIA_DETECTED ||
            state == BubbleState.MULTIPLE_MEDIA ||
            state == BubbleState.READY ||
            state == BubbleState.DOWNLOADING
        if (hasMedia && count > 0) {
            tvBadge.text = if (count > 99) "99+" else count.toString()
            tvBadge.visibility = VISIBLE
            startBounceAnimation()
        } else {
            tvBadge.visibility = GONE
            stopBounceAnimation()
            if (state == BubbleState.IDLE) {
                startPulseAnimation()
            }
        }
        invalidate()
        requestLayout()
        updateAccessibilityDescription()
    }

    private fun updateAccessibilityDescription() {
        contentDescription = when {
            currentState == BubbleState.RESOLVING || currentState == BubbleState.SCANNING ->
                context.getString(R.string.resolving_media)
            currentState == BubbleState.ERROR -> context.getString(R.string.scan_failed)
            currentState == BubbleState.DOWNLOADING -> context.getString(R.string.downloading)
            mediaCount > 0 -> context.getString(R.string.scan_finished_n, mediaCount)
            else -> context.getString(R.string.download)
        }
    }

    companion object {
        const val RESOLVING_TIMEOUT_MS = 8_000L

        /**
         * UI-G-06: Clamp vertical bubble position respecting top/bottom system and gesture insets.
         */
        fun clampSnapY(
            currentTop: Float,
            parentHeight: Int,
            bubbleHeight: Int,
            margin: Int,
            topInset: Int,
            bottomInset: Int,
            navBarHeight: Int
        ): Float {
            val minTop = (margin + topInset).toFloat()
            if (parentHeight <= 0) return currentTop.coerceAtLeast(minTop)
            val effectiveBottom = maxOf(navBarHeight, bottomInset)
            val maxTop = (parentHeight - bubbleHeight - margin - effectiveBottom).toFloat().coerceAtLeast(minTop)
            return currentTop.coerceIn(minTop, maxTop)
        }
    }

    fun hide() {
        isHidden = true
        visibility = GONE
    }

    fun show() {
        isHidden = false
        visibility = VISIBLE
    }

    fun isHidden(): Boolean = isHidden

    fun snapToNearestEdge() {
        val parentView = parent as? View ?: return
        val parentWidth = parentView.width
        val parentHeight = parentView.height
        if (parentWidth <= 0) return

        val currentCenterX = left + translationX + width / 2f
        val leftMargin = defaultMargin + insetLeft
        val rightMargin = defaultMargin + insetRight
        val targetX = if (currentCenterX < parentWidth / 2f) {
            leftMargin.toFloat() - left
        } else {
            (parentWidth - width - rightMargin).toFloat() - left
        }

        val currentTop = top + translationY
        val clampedTop = clampSnapY(
            currentTop = currentTop,
            parentHeight = parentHeight,
            bubbleHeight = height,
            margin = defaultMargin,
            topInset = insetTop,
            bottomInset = insetBottom,
            navBarHeight = navBarHeight
        )
        val targetY = clampedTop - top

        animate()
            .translationX(targetX)
            .translationY(targetY)
            .setDuration(250)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .withEndAction {
                val normX = (left + targetX) / parentWidth.toFloat()
                val normY = if (parentHeight > 0) (top + targetY) / parentHeight.toFloat() else 0f
                onPositionChangedListener?.invoke(normX, normY)
            }
            .start()
    }

    fun setNormalizedPosition(normX: Float, normY: Float) {
        post {
            val parentView = parent as? View ?: return@post
            val pw = parentView.width
            val ph = parentView.height
            if (pw <= 0 || ph <= 0) return@post
            val targetLeft = normX * pw
            val targetTop = normY * ph
            translationX = targetLeft - left
            translationY = targetTop - top
        }
    }

    private fun vibrate() {
        val vibrator = context.getSystemService(Vibrator::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(40)
        }
    }

    private fun startPulseAnimation() {
        stopBounceAnimation()
        pulseAnimation?.cancel()

        pulseAnimation = android.animation.ValueAnimator.ofFloat(0.96f, 1.04f, 0.96f).apply {
            duration = 2200
            repeatCount = android.animation.ValueAnimator.INFINITE
            interpolator = android.view.animation.DecelerateInterpolator(0.5f)
            addUpdateListener { animation ->
                val value = animation.animatedValue as Float
                scaleX = value
                scaleY = value
            }
            start()
        }
    }

    private fun startBounceAnimation() {
        stopPulseAnimation()
        bounceAnimation?.cancel()

        bounceAnimation = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 600
            interpolator = android.view.animation.OvershootInterpolator(2.0f)
            addUpdateListener { animation ->
                val fraction = animation.animatedFraction
                val scale = if (fraction < 0.5f) {
                    1.0f + 0.28f * (fraction / 0.5f)
                } else {
                    1.28f - 0.28f * ((fraction - 0.5f) / 0.5f)
                }
                scaleX = scale
                scaleY = scale
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    scaleX = 1f
                    scaleY = 1f
                }
            })
            start()
        }
    }

    private fun stopPulseAnimation() {
        pulseAnimation?.cancel()
        pulseAnimation = null
        scaleX = 1f
        scaleY = 1f
    }

    private fun stopBounceAnimation() {
        bounceAnimation?.cancel()
        bounceAnimation = null
        scaleX = 1f
        scaleY = 1f
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopPulseAnimation()
        stopBounceAnimation()
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
