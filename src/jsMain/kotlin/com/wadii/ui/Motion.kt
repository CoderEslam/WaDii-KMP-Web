package com.wadii.ui

import androidx.compose.runtime.*
import kotlinx.browser.window
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.w3c.dom.HTMLElement
import org.w3c.dom.events.Event
import org.w3c.dom.events.MouseEvent

/**
 * GSAP and three.js are loaded from index.html (UMD globals). Everything here degrades to a static,
 * fully visible UI when a library is missing (CDN down) or the user prefers reduced motion.
 */
object Motion {
    val gsap: dynamic get() = window.asDynamic().gsap
    val three: dynamic get() = window.asDynamic().THREE

    val reduced: Boolean get() = window.matchMedia("(prefers-reduced-motion: reduce)").matches
    val finePointer: Boolean get() = window.matchMedia("(hover: hover) and (pointer: fine)").matches

    /** True when GSAP tweens should run. */
    val enabled: Boolean get() = gsap != null && gsap != undefined && !reduced
    val hasThree: Boolean get() = three != null && three != undefined
}

/** A plain JS object from pairs, for GSAP / three.js option bags. */
fun obj(vararg pairs: Pair<String, Any?>): dynamic {
    val o: dynamic = js("({})")
    pairs.forEach { (k, v) -> o[k] = v }
    return o
}

/** `new ctor(...args)` for UMD constructors such as `THREE.Mesh`. */
fun construct(ctor: dynamic, vararg args: dynamic): dynamic = js("Reflect.construct(ctor, args)")

/**
 * Runs [action] once, the first time [el] enters the viewport. Uses IntersectionObserver rather than
 * ScrollTrigger start positions, which go stale while charts above are still loading and resizing the page
 * (that left whole sections hidden). Returns the cleanup.
 */
fun whenVisible(el: org.w3c.dom.Element, action: () -> Unit): () -> Unit {
    var done = false
    val io = construct(window.asDynamic().IntersectionObserver, { entries: dynamic, observer: dynamic ->
        // A fast scroll can batch several records for the element; any intersecting one counts.
        if (!done && (entries as Array<dynamic>).any { it.isIntersecting as Boolean }) {
            done = true
            observer.disconnect()
            action()
        }
    }, obj("rootMargin" to "0px 0px -6% 0px"))
    io.observe(el)
    return { io.disconnect() }
}

/**
 * The one orchestrated entrance of a section: its direct children rise and fade in with a stagger.
 * With [onScroll] the sequence waits until the section scrolls into view (plays once).
 */
@Composable
fun Reveal(
    classes: String? = null,
    stagger: Double = 0.07,
    y: Int = 22,
    delay: Double = 0.0,
    onScroll: Boolean = false,
    content: @Composable () -> Unit
) {
    Div(attrs = {
        if (classes != null) classes(*classNames(classes))
        ref { el ->
            var tween: dynamic = null
            var stopWatching: () -> Unit = {}
            if (Motion.enabled && el.childElementCount > 0) {
                val gsap = Motion.gsap
                tween = gsap.from(gsap.utils.toArray(el.children), obj(
                    "y" to y, "autoAlpha" to 0, "duration" to 0.7, "stagger" to stagger, "delay" to delay,
                    "ease" to "power3.out", "clearProps" to "transform,opacity,visibility", "paused" to onScroll
                ))
                if (onScroll) stopWatching = whenVisible(el) { tween.play() }
            }
            onDispose {
                stopWatching()
                tween?.revert() // restore, not freeze: a killed from() tween leaves elements hidden
            }
        }
    }) { content() }
}

private fun formatNumber(v: Double, decimals: Int): String =
    v.asDynamic().toLocaleString("en-US", obj("minimumFractionDigits" to decimals, "maximumFractionDigits" to decimals)) as String

/** A number that counts up from its previous value (from 0 on first show). Text is final under reduced motion. */
@Composable
fun CountUp(value: Double, decimals: Int = 0, prefix: String = "", suffix: String = "", classes: String? = null) {
    var el by remember { mutableStateOf<HTMLElement?>(null) }
    val shown = remember { obj("v" to 0.0) }
    Span(attrs = {
        if (classes != null) classes(*classNames(classes))
        ref { e ->
            el = e
            e.textContent = prefix + formatNumber(shown.v as Double, decimals) + suffix
            onDispose { Motion.gsap?.killTweensOf(shown); el = null }
        }
    })
    LaunchedEffect(el, value) {
        val e = el ?: return@LaunchedEffect
        if (!Motion.enabled) {
            shown.v = value
            e.textContent = prefix + formatNumber(value, decimals) + suffix
            return@LaunchedEffect
        }
        Motion.gsap.to(shown, obj(
            "v" to value, "duration" to 1.4, "ease" to "power2.out", "overwrite" to true,
            "onUpdate" to { e.textContent = prefix + formatNumber(shown.v as Double, decimals) + suffix }
        ))
    }
}

@Composable
fun CountUp(value: Int, classes: String? = null, suffix: String = "") = CountUp(value.toDouble(), 0, "", suffix, classes)

/**
 * A surface that leans toward the pointer in 3D (rotationX/Y via gsap.quickTo) with a soft glare.
 * Only on fine pointers with motion allowed; touch and reduced-motion users get a flat surface.
 */
@Composable
fun Tilt(classes: String? = null, max: Double = 7.0, content: @Composable () -> Unit) {
    Div(attrs = {
        classes(*classNames("tilt", "relative", classes))
        ref { el ->
            if (max <= 0.0 || !Motion.enabled || !Motion.finePointer) return@ref onDispose { }
            val gsap = Motion.gsap
            gsap.set(el, obj("transformPerspective" to 900))
            val rx = gsap.quickTo(el, "rotationX", obj("duration" to 0.5, "ease" to "power3"))
            val ry = gsap.quickTo(el, "rotationY", obj("duration" to 0.5, "ease" to "power3"))
            val move: (Event) -> Unit = { ev ->
                val m = ev as MouseEvent
                val r = el.getBoundingClientRect()
                val px = ((m.clientX - r.left) / r.width).coerceIn(0.0, 1.0)
                val py = ((m.clientY - r.top) / r.height).coerceIn(0.0, 1.0)
                ry((px - 0.5) * 2 * max)
                rx(-(py - 0.5) * 2 * max)
                el.style.setProperty("--gx", "${px * 100}%")
                el.style.setProperty("--gy", "${py * 100}%")
            }
            val leave: (Event) -> Unit = { rx(0); ry(0) }
            el.addEventListener("pointermove", move)
            el.addEventListener("pointerleave", leave)
            onDispose {
                el.removeEventListener("pointermove", move)
                el.removeEventListener("pointerleave", leave)
                gsap.killTweensOf(el)
            }
        }
    }) {
        content()
        if (max > 0.0) Div(attrs = { classes("tilt-glare"); attr("aria-hidden", "true") })
    }
}

/** What a three.js scene builder gets: the THREE namespace, scene, camera, host and a live pointer (-1..1). */
class Stage(val THREE: dynamic, val scene: dynamic, val camera: dynamic, val host: HTMLElement) {
    var pointerX = 0.0
    var pointerY = 0.0
    /** Extra cleanup the builder registers (GSAP tweens on meshes, etc.). */
    val disposers = mutableListOf<() -> Unit>()
}

/**
 * Hosts a decorative WebGL scene. [build] sets the scene up and returns a per-frame update `(seconds) -> Unit`.
 * Renders only while on screen, renders a single still frame under reduced motion, and frees every GPU
 * resource on dispose. Rebuilt when [key] changes (theme, data).
 */
@Composable
fun Stage3D(classes: String, key: Any?, label: String? = null, build: (Stage) -> (Double) -> Unit) {
    androidx.compose.runtime.key(key) {
        Div(attrs = {
            classes(*classNames("stage3d", classes))
            if (label == null) attr("aria-hidden", "true") else { attr("role", "img"); attr("aria-label", label) }
            ref { el ->
                if (!Motion.hasThree) return@ref onDispose { }
                val THREE = Motion.three
                val renderer = try {
                    construct(THREE.WebGLRenderer, obj("antialias" to true, "alpha" to true))
                } catch (e: Throwable) {
                    null
                } ?: return@ref onDispose { }
                renderer.setPixelRatio(kotlin.math.min(window.devicePixelRatio, 2.0))
                renderer.setClearColor(0x000000, 0)
                el.appendChild(renderer.domElement as org.w3c.dom.Node)

                val scene = construct(THREE.Scene)
                val camera = construct(THREE.PerspectiveCamera, 38, 1, 0.1, 100)
                val stage = Stage(THREE, scene, camera, el)
                val update = build(stage)

                fun resize() {
                    val w = el.clientWidth.coerceAtLeast(1)
                    val h = el.clientHeight.coerceAtLeast(1)
                    renderer.setSize(w, h, false)
                    camera.aspect = w.toDouble() / h
                    camera.updateProjectionMatrix()
                }
                resize()

                val reduced = Motion.reduced
                var frame = 0
                var running = false
                val start = window.performance.now()
                lateinit var loop: (Double) -> Unit
                loop = { now ->
                    update((now - start) / 1000.0)
                    renderer.render(scene, camera)
                    if (running) frame = window.requestAnimationFrame(loop)
                }
                fun play() { if (!running && !reduced) { running = true; frame = window.requestAnimationFrame(loop) } }
                fun pause() { running = false; window.cancelAnimationFrame(frame) }

                if (reduced) { update(2.0); renderer.render(scene, camera) }

                val ro = construct(window.asDynamic().ResizeObserver, {
                    resize()
                    if (reduced || !running) renderer.render(scene, camera)
                })
                ro.observe(el)
                val io = construct(window.asDynamic().IntersectionObserver, { entries: dynamic ->
                    val latest = (entries as Array<dynamic>).last()
                    if (latest.isIntersecting as Boolean) play() else pause()
                })
                io.observe(el)

                val onMove: (Event) -> Unit = { ev ->
                    val m = ev as MouseEvent
                    val r = el.getBoundingClientRect()
                    stage.pointerX = (((m.clientX - r.left) / r.width) * 2 - 1).coerceIn(-1.0, 1.0)
                    stage.pointerY = (((m.clientY - r.top) / r.height) * 2 - 1).coerceIn(-1.0, 1.0)
                }
                window.addEventListener("pointermove", onMove)

                onDispose {
                    pause()
                    ro.disconnect()
                    io.disconnect()
                    window.removeEventListener("pointermove", onMove)
                    stage.disposers.forEach { it() }
                    scene.traverse { o: dynamic ->
                        o.geometry?.dispose()
                        val m = o.material
                        if (m != null) {
                            if (js("Array").isArray(m) as Boolean) (m as Array<dynamic>).forEach { it.dispose() } else m.dispose()
                        }
                    }
                    renderer.dispose()
                    renderer.forceContextLoss()
                    (renderer.domElement as org.w3c.dom.Element).remove()
                }
            }
        })
    }
}
