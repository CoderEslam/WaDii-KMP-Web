package com.wadii.ui

import androidx.compose.runtime.Composable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * The two 3D moments of the app, both built from primitives (no model files to load):
 * - [WheelScene]: a spinning wheel behind a fixed yellow brake caliper with a drift of sparks. The garage
 *   in one object; used on the home hero and the sign-in panel.
 * - [ActivityTerrain]: the admin "system pulse", one column per day of platform events.
 */

private fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t

@Composable
fun WheelScene(classes: String, tyre: Int = 0x141A26, sparks: Boolean = true) {
    Stage3D(classes, key = tyre) { s ->
        val T = s.THREE
        s.camera.position.set(0, 0, 6.2)

        s.scene.add(construct(T.AmbientLight, 0xffffff, 0.55))
        val key = construct(T.DirectionalLight, 0xffffff, 1.1)
        key.position.set(3, 4, 5)
        s.scene.add(key)
        val warm = construct(T.PointLight, 0xFFD300, 0.8, 12)
        warm.position.set(-2.5, -1.5, 2.5)
        s.scene.add(warm)

        val assembly = construct(T.Group)
        s.scene.add(assembly)
        val wheel = construct(T.Group)
        assembly.add(wheel)

        val rubber = construct(T.MeshStandardMaterial, obj("color" to tyre, "roughness" to 0.85, "metalness" to 0.05))
        val alloy = construct(T.MeshStandardMaterial, obj("color" to 0xC9D2DE, "roughness" to 0.28, "metalness" to 0.85))
        val steel = construct(T.MeshStandardMaterial, obj("color" to 0x6B7686, "roughness" to 0.45, "metalness" to 0.7))
        val brand = construct(T.MeshStandardMaterial, obj("color" to 0xFFD300, "roughness" to 0.35, "metalness" to 0.2))

        wheel.add(construct(T.Mesh, construct(T.TorusGeometry, 1.28, 0.42, 28, 72), rubber))
        // Tread blocks around the tyre so the spin reads.
        for (i in 0 until 36) {
            val a = i * 2 * PI / 36
            val block = construct(T.Mesh, construct(T.BoxGeometry, 0.12, 0.2, 0.62), rubber)
            block.position.set(cos(a) * 1.68, sin(a) * 1.68, 0)
            block.rotation.z = a
            wheel.add(block)
        }
        wheel.add(construct(T.Mesh, construct(T.TorusGeometry, 0.9, 0.07, 16, 64), alloy))
        for (i in 0 until 5) {
            val a = i * 2 * PI / 5
            val spoke = construct(T.Mesh, construct(T.BoxGeometry, 0.17, 0.82, 0.12), alloy)
            spoke.position.set(cos(a + PI / 2) * 0.47, sin(a + PI / 2) * 0.47, 0.04)
            spoke.rotation.z = a
            wheel.add(spoke)
        }
        val hub = construct(T.Mesh, construct(T.CylinderGeometry, 0.2, 0.2, 0.22, 24), alloy)
        hub.rotation.x = PI / 2
        wheel.add(hub)
        val disc = construct(T.Mesh, construct(T.CylinderGeometry, 0.8, 0.8, 0.05, 48), steel)
        disc.rotation.x = PI / 2
        disc.position.z = -0.16
        wheel.add(disc)

        // The caliper does not spin with the wheel.
        val caliper = construct(T.Mesh, construct(T.TorusGeometry, 0.74, 0.13, 14, 24, PI / 2.8), brand)
        caliper.position.z = -0.06
        caliper.rotation.z = PI / 5
        assembly.add(caliper)

        var points: dynamic = null
        if (sparks) {
            val n = 140
            val pos = js("new Float32Array(n * 3)")
            for (i in 0 until n) {
                pos[i * 3] = (js("Math.random()") as Double - 0.5) * 9
                pos[i * 3 + 1] = (js("Math.random()") as Double - 0.5) * 6
                pos[i * 3 + 2] = (js("Math.random()") as Double - 0.5) * 4 - 1
            }
            val geo = construct(T.BufferGeometry)
            geo.setAttribute("position", construct(T.BufferAttribute, pos, 3))
            points = construct(T.Points, geo, construct(T.PointsMaterial, obj(
                "color" to 0xFFD300, "size" to 0.045, "transparent" to true, "opacity" to 0.75
            )))
            s.scene.add(points)
        }

        assembly.rotation.y = -0.45
        // Entrance: the wheel rolls in from the right.
        if (Motion.enabled) {
            val t1 = Motion.gsap.from(assembly.position, obj("x" to 3.5, "duration" to 1.4, "ease" to "power3.out"))
            val t2 = Motion.gsap.from(wheel.rotation, obj("z" to 6.0, "duration" to 1.4, "ease" to "power3.out"))
            s.disposers += { t1.kill(); t2.kill() }
        }

        val update: (Double) -> Unit = { t ->
            wheel.rotation.z = (wheel.rotation.z as Double) - 0.012
            assembly.rotation.y = lerp(assembly.rotation.y as Double, -0.45 + s.pointerX * 0.35, 0.05)
            assembly.rotation.x = lerp(assembly.rotation.x as Double, s.pointerY * 0.22, 0.05)
            assembly.position.y = sin(t * 1.1) * 0.06
            if (points != null) {
                points.rotation.y = t * 0.04
                points.position.y = sin(t * 0.5) * 0.15
            }
        }
        update
    }
}

/**
 * One extruded column per day (oldest left, today right and in brand yellow), growing in with a GSAP
 * stagger, under a slow orbiting camera. [values] must already be shown as numbers or in a chart nearby:
 * this is the ambient view, the SVG trend chart is the readable one.
 */
@Composable
fun ActivityTerrain(values: List<Int>, classes: String) {
    Stage3D(classes, key = values) { s ->
        val T = s.THREE
        val n = values.size.coerceAtLeast(1)
        val peak = max(1, values.maxOrNull() ?: 1)
        val gap = 0.62
        val span = (n - 1) * gap

        s.scene.add(construct(T.AmbientLight, 0x9fb4d6, 0.7))
        val key = construct(T.DirectionalLight, 0xffffff, 0.9)
        key.position.set(4, 8, 6)
        s.scene.add(key)
        val glow = construct(T.PointLight, 0xFFD300, 1.6, 9)
        glow.position.set(span / 2, 2.6, 1.5)
        s.scene.add(glow)

        val grid = construct(T.GridHelper, 14, 28, 0x24406B, 0x15284A)
        grid.position.y = -0.001
        s.scene.add(grid)

        val past = construct(T.MeshStandardMaterial, obj("color" to 0x5B93D6, "roughness" to 0.45, "metalness" to 0.25))
        val today = construct(T.MeshStandardMaterial, obj(
            "color" to 0xFFD300, "roughness" to 0.3, "metalness" to 0.2, "emissive" to 0x5A4500
        ))
        val group = construct(T.Group)
        group.position.x = -span / 2
        s.scene.add(group)

        val columns = values.mapIndexed { i, v ->
            val h = 0.08 + (v.toDouble() / peak) * 2.6
            val geo = construct(T.BoxGeometry, 0.42, h, 0.42)
            geo.translate(0, h / 2, 0) // grow from the floor
            val mesh = construct(T.Mesh, geo, if (i == n - 1) today else past)
            mesh.position.x = i * gap
            group.add(mesh)
            mesh
        }

        if (Motion.enabled) {
            val scales = columns.map { it.scale }.toTypedArray()
            val tw = Motion.gsap.from(scales, obj(
                "y" to 0.001, "duration" to 1.1, "ease" to "back.out(1.6)", "stagger" to 0.05, "delay" to 0.2
            ))
            s.disposers += { tw.kill() }
        }

        // Far enough that the whole row, including today's column at the end, stays in frame.
        val radius = max(10.0, span * 1.3)
        val update: (Double) -> Unit = { t ->
            val a = 0.45 + sin(t * 0.18) * 0.22 + s.pointerX * 0.1
            s.camera.position.set(sin(a) * radius, 4.4 - s.pointerY * 0.6, cos(a) * radius)
            s.camera.lookAt(0, 0.9, 0)
            glow.intensity = 1.3 + sin(t * 2.2) * 0.3
        }
        update
    }
}
