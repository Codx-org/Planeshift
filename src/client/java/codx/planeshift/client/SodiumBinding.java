package codx.planeshift.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import org.jspecify.annotations.Nullable;

import codx.planeshift.Planeshift;
import codx.planeshift.client.mixin.MinecraftAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;

/**
 * Optional integration hooks for Sodium when rendering and meshing destination worlds.
 */
public final class SodiumBinding {
	private static final int SODIUM_HAS_LIGHT_DATA = 2;

	private static @Nullable MethodHandle trackerOf;
	private static @Nullable MethodHandle statusAdded;
	private static boolean looked;

	private SodiumBinding() {
	}

	/**
	 * Temporarily points {@code Minecraft.levelRenderer} at {@code renderer} while running
	 * {@code action} so renderer-aware hooks see the destination renderer.
	 */
	public static void as(LevelRenderer renderer, Runnable action) {
		Minecraft client = Minecraft.getInstance();
		LevelRenderer previous = client.levelRenderer;

		if (previous == renderer) {
			action.run();
			return;
		}

		((MinecraftAccessor) client).planeshift$setLevelRenderer(renderer);
		try {
			action.run();
		} finally {
			((MinecraftAccessor) client).planeshift$setLevelRenderer(previous);
		}
	}

	/**
	 * Notifies Sodium's {@code ChunkTracker} that light data has arrived for a column.
	 */
	public static void lightArrived(ClientLevel level, int chunkX, int chunkZ) {
		if (!looked) {
			looked = true;
			try {
				MethodHandles.Lookup lookup = MethodHandles.publicLookup();
				Class<?> holderClass = Class.forName(
						"net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTrackerHolder");
				Class<?> trackerClass = Class.forName(
						"net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTracker");
				trackerOf = lookup.findStatic(holderClass, "get",
						MethodType.methodType(trackerClass, ClientLevel.class));
				statusAdded = lookup.findVirtual(trackerClass, "onChunkStatusAdded",
						MethodType.methodType(void.class, int.class, int.class, int.class));
			} catch (ReflectiveOperationException | LinkageError ignored) {
				trackerOf = null;
			}
		}

		if (trackerOf == null) {
			return;
		}

		try {
			Object tracker = trackerOf.invoke(level);
			statusAdded.invoke(tracker, chunkX, chunkZ, SODIUM_HAS_LIGHT_DATA);
		} catch (Throwable t) {
			Planeshift.LOGGER.warn("Could not tell Sodium a column is lit", t);
			trackerOf = null;
		}
	}
}
