package com.tacz.legacy.client.input

import net.minecraft.client.settings.KeyBinding
import net.minecraftforge.client.settings.KeyConflictContext
import net.minecraftforge.fml.client.registry.ClientRegistry
import org.lwjgl.input.Keyboard

internal object LegacyKeyBindings {
    private const val CATEGORY: String = "key.category.tacz"
    private const val MOUSE_LEFT: Int = -100
    private const val MOUSE_RIGHT: Int = -99

    internal val SHOOT: KeyBinding = KeyBinding("key.tacz.shoot.desc", KeyConflictContext.IN_GAME, MOUSE_LEFT, CATEGORY)
    internal val AIM: KeyBinding = KeyBinding("key.tacz.aim.desc", KeyConflictContext.IN_GAME, MOUSE_RIGHT, CATEGORY)
    internal val RELOAD: KeyBinding = KeyBinding("key.tacz.reload.desc", KeyConflictContext.IN_GAME, Keyboard.KEY_R, CATEGORY)
    internal val FIRE_SELECT: KeyBinding = KeyBinding("key.tacz.fire_select.desc", KeyConflictContext.IN_GAME, Keyboard.KEY_G, CATEGORY)
    internal val INSPECT: KeyBinding = KeyBinding("key.tacz.inspect.desc", KeyConflictContext.IN_GAME, Keyboard.KEY_H, CATEGORY)
    internal val MELEE: KeyBinding = KeyBinding("key.tacz.melee.desc", KeyConflictContext.IN_GAME, Keyboard.KEY_V, CATEGORY)
    internal val INTERACT: KeyBinding = KeyBinding("key.tacz.interact.desc", KeyConflictContext.IN_GAME, Keyboard.KEY_O, CATEGORY)
    internal val REFIT: KeyBinding = KeyBinding("key.tacz.refit.desc", KeyConflictContext.IN_GAME, Keyboard.KEY_Z, CATEGORY)
    internal val ZOOM_SWITCH: KeyBinding = KeyBinding("key.tacz.zoom_switch.desc", KeyConflictContext.IN_GAME, Keyboard.KEY_N, CATEGORY)
    internal val FPV_RETURN: KeyBinding = KeyBinding("key.tacz.fpv_return.desc", KeyConflictContext.IN_GAME, Keyboard.KEY_B, CATEGORY)
    internal val CRAWL: KeyBinding = KeyBinding("key.tacz.crawl.desc", KeyConflictContext.IN_GAME, Keyboard.KEY_C, CATEGORY)
    internal val OPEN_SETTINGS: KeyBinding = KeyBinding("key.tacz.open_settings.desc", KeyConflictContext.IN_GAME, Keyboard.KEY_K, CATEGORY)

    private var registered: Boolean = false

    internal fun registerAll(): Unit {
        if (registered) {
            return
        }
        registered = true
        ClientRegistry.registerKeyBinding(SHOOT)
        ClientRegistry.registerKeyBinding(AIM)
        ClientRegistry.registerKeyBinding(RELOAD)
        ClientRegistry.registerKeyBinding(FIRE_SELECT)
        ClientRegistry.registerKeyBinding(INSPECT)
        ClientRegistry.registerKeyBinding(MELEE)
        ClientRegistry.registerKeyBinding(INTERACT)
        ClientRegistry.registerKeyBinding(REFIT)
        ClientRegistry.registerKeyBinding(ZOOM_SWITCH)
        ClientRegistry.registerKeyBinding(FPV_RETURN)
        ClientRegistry.registerKeyBinding(CRAWL)
        ClientRegistry.registerKeyBinding(OPEN_SETTINGS)
    }
}
