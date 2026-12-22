package net.runelite.cpudrawdistance;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * Reflective bridge to the game client's software (CPU) renderer draw distance.
 *
 * <p>In RuneLite 1.13.x the top-level scene implementation ({@code eu}) keeps the
 * CPU draw distance in the int field {@code bb} (initialised from the game's
 * draw-distance preference, default 25) and exposes the client's own setter
 * {@code public static void pf(eu scene, int distance)}. {@code pf} clamps the
 * value to 25..90, resizes the renderer's culling bitsets and updates the scene
 * state used by the software renderer. GPU rendering uses a separate static field,
 * so this only affects normal (non-GPU) rendering.</p>
 */
final class CpuSceneDistance
{
	static final int MIN_DISTANCE = 25;
	static final int MAX_DISTANCE = 90;

	private static final String DISTANCE_FIELD = "bb";
	private static final String APPLY_METHOD = "pf";

	// Base map-loading radius before RuneLite's expanded-map-loading chunks are
	// added, as used by the CPU renderer on 1.13.x. Each extra chunk is 8 tiles,
	// and the client's setExpandedMapLoading accepts 0..5 extra chunks.
	private static final int BASE_LOADED_RADIUS = 48;
	private static final int CHUNK_SIZE = 8;
	private static final int MAX_EXTRA_CHUNKS = 5;

	private final Field distanceField;
	private final Method applyMethod;

	private CpuSceneDistance(Field distanceField, Method applyMethod)
	{
		this.distanceField = distanceField;
		this.applyMethod = applyMethod;
	}

	/**
	 * Resolves the CPU draw distance hooks on the concrete scene class, or returns
	 * {@code null} when this client build does not have the expected hooks.
	 */
	static CpuSceneDistance resolve(Class<?> sceneClass)
	{
		if (sceneClass == null)
		{
			return null;
		}
		try
		{
			Field field = sceneClass.getDeclaredField(DISTANCE_FIELD);
			if (field.getType() != int.class || Modifier.isStatic(field.getModifiers()))
			{
				return null;
			}
			Method method = sceneClass.getDeclaredMethod(APPLY_METHOD, sceneClass, int.class);
			if (!Modifier.isStatic(method.getModifiers()) || method.getReturnType() != void.class)
			{
				return null;
			}
			field.setAccessible(true);
			method.setAccessible(true);
			return new CpuSceneDistance(field, method);
		}
		catch (ReflectiveOperationException | RuntimeException e)
		{
			return null;
		}
	}

	int read(Object scene) throws ReflectiveOperationException
	{
		return distanceField.getInt(scene);
	}

	/**
	 * Applies the draw distance through the client's own scene setter. The value is
	 * clamped to 25..90 just like the client does internally.
	 */
	void apply(Object scene, int distance) throws ReflectiveOperationException
	{
		try
		{
			applyMethod.invoke(null, scene, clamp(distance));
		}
		catch (InvocationTargetException e)
		{
			Throwable cause = e.getCause();
			if (cause instanceof ReflectiveOperationException)
			{
				throw (ReflectiveOperationException) cause;
			}
			throw e;
		}
	}

	/** Keeps a requested distance within the range the client's CPU renderer supports. */
	static int clamp(int distance)
	{
		return Math.max(MIN_DISTANCE, Math.min(MAX_DISTANCE, distance));
	}

	/**
	 * Number of extra 8-tile map-loading chunks needed so the world map is loaded
	 * out to {@code distance} tiles, capped at RuneLite's maximum of 5 chunks.
	 */
	static int requiredExpandedChunks(int distance)
	{
		int extraTiles = Math.max(0, clamp(distance) - BASE_LOADED_RADIUS);
		return Math.min(MAX_EXTRA_CHUNKS, (extraTiles + CHUNK_SIZE - 1) / CHUNK_SIZE);
	}
}
