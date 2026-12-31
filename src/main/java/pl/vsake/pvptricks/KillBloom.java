package pl.vsake.pvptricks;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryStack;

/**
 * Wygląd kill effectu: kwiat wiśni z płatkami, czarna dziura, piorun, lód albo supernowa. Wszystko liczy karta
 * graficzna (shader kill_bloom) z gotowej siatki {@link KillMesh}: na klatkę idą 32 bajty i jedno rysowanie na
 * efekt, bez cząsteczek gry i ich kolizji. Bez trwającego efektu nie robi nic.
 */
public final class KillBloom {
	private static final double LIFE = 3.4;
	/** Tyle efektów naraz; kolejny zastępuje najstarszy. */
	private static final int SLOTS = 4;
	private static final int UBO_SIZE = new Std140SizeCalculator().putVec4().putVec4().get();

	/** @param floor wysokość podłogi względem środka wybuchu; -100: brak */
	private record Burst(Vec3 center, float floor, float seed, int petals, int style, long born) {
	}

	private static final BindGroupLayout INFO = BindGroupLayout.builder().withUniform("KillInfo", UniformType.UNIFORM_BUFFER).build();
	/** Kolor przemnożony przez alfę: światło dodaje się do obrazu, płatki go zasłaniają. Głębia tylko do odczytu. */
	private static final RenderPipeline PIPELINE = RenderPipeline.builder()
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withBindGroupLayout(INFO)
			.withLocation(Identifier.fromNamespaceAndPath("pvptricks", "pipeline/kill_bloom"))
			.withVertexShader(Identifier.fromNamespaceAndPath("pvptricks", "core/kill_bloom"))
			.withFragmentShader(Identifier.fromNamespaceAndPath("pvptricks", "core/kill_bloom"))
			.withColorTargetState(new ColorTargetState(new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ZERO, BlendFactor.ONE)))
			.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
			.withCull(false)
			.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.build();

	private static final Deque<Burst> BURSTS = new ArrayDeque<>();
	private static final GpuBuffer[] INFOS = new GpuBuffer[SLOTS];
	private static GpuBuffer mesh;
	private static boolean ready;
	private static boolean failed;
	private static int failures;
	private static long nextTry;

	private KillBloom() {
	}

	public static void init() {
		LevelRenderEvents.END_MAIN.register(KillBloom::render);
	}

	/** Shader i siatka powstają po wejściu na serwer, a nie przy pierwszym zabójstwie, gdzie byłoby widać przycięcie. */
	public static void warmUp() {
		if (ready || failed || !PvpTricksMod.config.killFx) return;
		prepare();
	}

	private static boolean prepare() {
		if (ready) return true;
		long now = System.currentTimeMillis();
		if (failed || now < nextTry) return false;
		try {
			// Tuż po przeładowaniu zasobów shader bywa jeszcze niewczytany, stąd kilka prób.
			if (RenderSystem.getCompiledPipelineNullable(PIPELINE) == null) throw new IllegalStateException("shader kill_bloom się nie skompilował");
			if (mesh == null) mesh = RenderSystem.getDevice().createBuffer(() -> "Shake kill bloom", GpuBuffer.USAGE_VERTEX, KillMesh.build());
			for (int i = 0; i < SLOTS; i++) {
				if (INFOS[i] == null) INFOS[i] = RenderSystem.getDevice().createBuffer(() -> "Shake kill bloom UBO", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UBO_SIZE);
			}
			ready = true;
		} catch (RuntimeException e) {
			nextTry = now + 5000;
			if (++failures >= 3) fail(e);
		}
		return ready;
	}

	private static void fail(RuntimeException e) {
		failed = true;
		BURSTS.clear();
		PvpTricksMod.LOGGER.warn("Kill effect bez grafiki, zostaje napis i dźwięk: {}", e.toString());
	}

	/**
	 * @param floorY wysokość podłogi w świecie albo NaN
	 * @param style numer wyglądu w shaderze ({@link Config.KillStyle})
	 */
	public static void spawn(Vec3 center, double floorY, int petals, int style) {
		if (failed) return;
		if (BURSTS.size() >= SLOTS) BURSTS.removeFirst();
		float floor = Double.isNaN(floorY) ? -100f : (float) (floorY - center.y);
		BURSTS.addLast(new Burst(center, floor, ThreadLocalRandom.current().nextFloat(), Math.clamp(petals, 0, KillMesh.MAX_PETALS), style, System.nanoTime()));
	}

	public static void clear() {
		BURSTS.clear();
	}

	private static void render(LevelRenderContext context) {
		if (BURSTS.isEmpty()) return;
		long now = System.nanoTime();
		BURSTS.removeIf(b -> now - b.born > LIFE * 1.0e9);
		if (BURSTS.isEmpty() || !prepare()) return;
		try {
			draw(context.levelState().cameraRenderState.pos, now);
		} catch (RuntimeException e) {
			fail(e);
		}
	}

	private static void draw(Vec3 camera, long now) {
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		int slot = 0;
		for (Burst b : BURSTS) {
			try (MemoryStack stack = MemoryStack.stackPush()) {
				Std140Builder info = Std140Builder.onStack(stack, UBO_SIZE);
				info.putVec4((float) (b.center.x - camera.x), (float) (b.center.y - camera.y), (float) (b.center.z - camera.z), (float) ((now - b.born) / 1.0e9));
				info.putVec4(b.floor, (float) LIFE, b.seed, b.style);
				encoder.writeToBuffer(INFOS[slot++].slice(), info.get());
			}
		}

		GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy());
		RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		GpuBuffer indexBuffer = indices.getBuffer(KillMesh.QUADS * 6);
		RenderTarget target = net.minecraft.client.Minecraft.getInstance().gameRenderer.mainRenderTarget();
		try (RenderPass pass = encoder.createRenderPass(() -> "Shake kill bloom", target.getColorTextureView(), Optional.empty(),
				target.getDepthTextureView(), OptionalDouble.empty())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", transforms);
			pass.setVertexBuffer(0, mesh.slice());
			pass.setIndexBuffer(indexBuffer, indices.type());
			slot = 0;
			for (Burst b : BURSTS) {
				pass.setUniform("KillInfo", INFOS[slot++]);
				pass.drawIndexed((KillMesh.FIXED + b.petals) * 6, 1, 0, 0, 0);
			}
		}
	}
}
