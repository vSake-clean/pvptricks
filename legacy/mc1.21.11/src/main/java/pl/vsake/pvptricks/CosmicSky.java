package pl.vsake.pvptricks;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.MappableRingBuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.RawProjectionMatrix;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.state.SkyRenderState;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.dimension.DimensionType;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Kosmiczne niebo rysowane jednym shaderem (assets/pvptricks/shaders/core/cosmic_sky): w Overworldzie gwiazdy
 * z realistycznym rozkładem jasności i migotaniem, Droga Mleczna z pyłem, mgławice w kolorach akcentu klienta,
 * planeta z pierścieniami, księżyc z fazami, zorza polarna i spadające gwiazdy; w Endzie czarna dziura z dyskiem
 * i ugięciem światła; w menu i za ClickGUI ruchome tło z tego samego shadera. Droga Mleczna i szum są liczone
 * raz w tle ({@link CosmicBake}); co klatkę idzie tylko 608 bajtów parametrów.
 */
public final class CosmicSky {
	private static final int METEOR_SLOTS = 6;
	private static final int UBO_SIZE;

	static {
		Std140SizeCalculator size = new Std140SizeCalculator().putMat4f();
		for (int i = 0; i < 16 + METEOR_SLOTS * 3; i++) size.putVec4();
		UBO_SIZE = size.get();
	}

	/**
	 * Kolor przemnożony przez alfę: alfa 0 dodaje światło (gwiazdy, mgławice), alfa 1 zasłania (planeta, księżyc,
	 * całe niebo Endu). Alfa bufora zostaje nietknięta.
	 */
	private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
			.withLocation(Identifier.of("pvptricks", "pipeline/cosmic_sky"))
			.withVertexShader(Identifier.of("pvptricks", "core/cosmic_sky"))
			.withFragmentShader(Identifier.of("pvptricks", "core/cosmic_sky"))
			.withSampler("Sampler0")
			.withSampler("Sampler1")
			.withUniform("CosmicInfo", UniformType.UNIFORM_BUFFER)
			.withBlend(new BlendFunction(SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA, SourceFactor.ZERO, DestFactor.ONE))
			.withDepthWrite(false)
			.withCull(false)
			.withVertexFormat(VertexFormats.POSITION, VertexFormat.DrawMode.QUADS)
			.build();

	/** Tło menu i ClickGUI: nieprzezroczyste, do własnej tekstury bez bufora głębi. */
	private static final RenderPipeline BACKDROP_PIPELINE = RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
			.withLocation(Identifier.of("pvptricks", "pipeline/cosmic_backdrop"))
			.withVertexShader(Identifier.of("pvptricks", "core/cosmic_sky"))
			.withFragmentShader(Identifier.of("pvptricks", "core/cosmic_sky"))
			.withSampler("Sampler0")
			.withSampler("Sampler1")
			.withUniform("CosmicInfo", UniformType.UNIFORM_BUFFER)
			.withoutBlend()
			.withDepthWrite(false)
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
			.withCull(false)
			.withVertexFormat(VertexFormats.POSITION, VertexFormat.DrawMode.QUADS)
			.build();

	private static final Identifier BACKDROP_ID = Identifier.of("pvptricks", "cosmic_backdrop");

	private static GpuBuffer cube;
	private static MappableRingBuffer info;
	private static MappableRingBuffer backdropInfo;
	private static RawProjectionMatrix backdropProjection;
	private static BackdropTexture backdrop;
	private static GpuTexture milkyWayTexture;
	private static GpuTexture noiseTexture;
	private static GpuTextureView milkyWayView;
	private static GpuTextureView noiseView;
	private static volatile ByteBuffer[] baked;
	private static boolean bakeStarted;
	private static boolean uploaded;
	private static boolean checked;
	private static int compileFailures;
	private static long nextCompileCheck;
	private static boolean failed;
	private static long readyAt;

	private static final long START = System.nanoTime();

	private static final class Meteor {
		final Vector3f start;
		final Vector3f dir;
		final long born;
		final long life;
		final float speed;
		final float tail;
		final float peak;
		final float width;

		Meteor(Vector3f start, Vector3f dir, long born, long life, float speed, float tail, float peak, float width) {
			this.start = start;
			this.dir = dir;
			this.born = born;
			this.life = life;
			this.speed = speed;
			this.tail = tail;
			this.peak = peak;
			this.width = width;
		}
	}

	private static final List<Meteor> METEORS = new ArrayList<>();
	private static final Random RANDOM = Random.create();
	private static long nextMeteor;
	private static long nextShowerMeteor;
	private static int showerLeft;
	private static Vector3f radiant;

	/** Parametry jednej klatki shadera (blok CosmicInfo). */
	private static final class Frame {
		final Matrix4f toStars = new Matrix4f();
		float night;
		float meteorBrightness;
		int mode;
		boolean planet;
		boolean aurora;
		boolean ground;
		boolean meteors;
		final Vector3f sun = new Vector3f(0f, 1f, 0f);
		final Vector3f moon = new Vector3f(0f, -1f, 0f);
		float moonRadius;
		float moonPhase;
		float moonVisible;
		float day;
		float[] galCenter = CosmicBake.GAL_CENTER;
		float[] galNormal = CosmicBake.GAL_NORMAL;
		final Vector3f flash = new Vector3f(0f, 1f, 0f);
		float flashIntensity;
	}

	/** Tekstura tła menu podpięta pod identyfikator, żeby GUI rysowało ją jak każdy obrazek. */
	private static final class BackdropTexture extends AbstractTexture {
		int width;
		int height;

		void set(GpuTexture texture, GpuTextureView view, int width, int height) {
			if (glTextureView != null) glTextureView.close();
			if (glTexture != null) glTexture.close();
			glTexture = texture;
			glTextureView = view;
			sampler = RenderSystem.getSamplerCache().get(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, false);
			this.width = width;
			this.height = height;
		}
	}

	private CosmicSky() {
	}

	private static boolean active() {
		Config cfg = PvpTricksMod.config;
		MinecraftClient client = MinecraftClient.getInstance();
		return cfg.cosmicSky && !failed && client.world != null && client.world.getRegistryKey() == World.OVERWORLD;
	}

	/** Z SkyRendering.renderStars: czy schować gwiazdy gry. */
	public static boolean hidesVanillaStars() {
		return active() && PvpTricksMod.config.cosmicHideStars;
	}

	/** Z SkyRendering.renderMoon: czy schować płaski księżyc gry (rysuje go shader). */
	public static boolean hidesVanillaMoon() {
		return active() && PvpTricksMod.config.cosmicMoon;
	}

	/** Kolor nieba: nocą zamiast czerni głęboki granat. Ściemnia się razem z jasnością nieba, bez skoku. */
	public static int skyColor(int color) {
		if (!active() || !PvpTricksMod.config.cosmicSkyColor) return color;
		float r = ColorHelper.getRed(color) / 255f, g = ColorHelper.getGreen(color) / 255f, b = ColorHelper.getBlue(color) / 255f;
		float lum = 0.3f * r + 0.59f * g + 0.11f * b;
		float night = MathHelper.clamp(1f - lum / 0.22f, 0f, 1f);
		night = night * night * (3f - 2f * night) * PvpTricksMod.config.cosmicStrength / 100f;
		if (night <= 0f) return color;
		return ColorHelper.lerp(night, color, 0xFF0A1030 | (color & 0xFF000000));
	}

	/** Z końca przebiegu nieba w Overworldzie (WorldRendererMixin), po słońcu i księżycu gry. */
	public static void render(SkyRenderState state) {
		Config cfg = PvpTricksMod.config;
		// Jasność gwiazd gry rośnie płynnie od zmierzchu (0) do nocy (0,5).
		float dark = MathHelper.clamp(state.starBrightness * 2f, 0f, 1f);
		float v = Math.max(dark * state.rainGradient, cfg.cosmicDay ? 0.18f * state.rainGradient : 0f) * cfg.cosmicStrength / 100f;
		boolean moon = cfg.cosmicMoon && state.moonPhase != null;
		// W dzień rysujemy tylko księżyc, więc gdy jest pod horyzontem, nie ma czego rysować.
		boolean moonUp = moon && MathHelper.cos(state.moonAngle) > -0.1f;
		if (!active() || (v <= 0.003f && !moonUp)) {
			METEORS.clear();
			return;
		}
		try {
			if (!prepare()) return;
			updateMeteors(System.currentTimeMillis(), v);

			Matrix4f stars = new Matrix4f().rotationY(-MathHelper.HALF_PI).rotateX(state.starAngle);
			Frame f = new Frame();
			stars.transpose(f.toStars);
			celestial(f.toStars, state.sunAngle, f.sun);
			f.night = v > 0.003f ? v : 0f;
			f.meteorBrightness = v;
			f.planet = cfg.cosmicPlanet;
			f.aurora = cfg.cosmicAurora;
			f.meteors = true;
			if (moon) {
				celestial(f.toStars, state.moonAngle, f.moon);
				f.moonRadius = CosmicBake.MOON_RADIUS;
				// Faza 0 to pełnia, 4 nów: kąt między słońcem a ziemią widziany z księżyca.
				f.moonPhase = state.moonPhase.getIndex() * MathHelper.PI / 4f;
				f.moonVisible = state.rainGradient;
				f.day = 1f - dark;
			}
			Framebuffer fb = MinecraftClient.getInstance().getFramebuffer();
			draw(PIPELINE, info, f, RenderSystem.getModelViewMatrix(), fb.getColorAttachmentView(), fb.getDepthAttachmentView());
		} catch (RuntimeException e) {
			fail(e);
		}
	}

	/** Z końca przebiegu nieba w Endzie: kosmos z czarną dziurą w miejsce nieba gry, razem z błyskiem Endu. */
	public static void renderEnd(SkyRenderState state) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.cosmicSky || !cfg.cosmicEndHole || failed || MinecraftClient.getInstance().world == null) return;
		try {
			if (!prepare()) return;
			Frame f = new Frame();
			f.mode = 1;
			f.night = 1f;
			f.galCenter = CosmicBake.END_GAL_CENTER;
			f.galNormal = CosmicBake.END_GAL_NORMAL;
			if (state.endFlashIntensity > 1.0e-5f) {
				// Jak SkyRendering.drawEndLightFlash: obrót o 180 - yaw wokół Y i -90 - pitch wokół X.
				new Matrix4f().rotationY((180f - state.endFlashYaw) * MathHelper.RADIANS_PER_DEGREE)
						.rotateX((-90f - state.endFlashPitch) * MathHelper.RADIANS_PER_DEGREE)
						.transformDirection(f.flash.set(0f, 1f, 0f)).normalize();
				f.flashIntensity = state.endFlashIntensity;
			}
			Framebuffer fb = MinecraftClient.getInstance().getFramebuffer();
			draw(PIPELINE, info, f, RenderSystem.getModelViewMatrix(), fb.getColorAttachmentView(), fb.getDepthAttachmentView());
		} catch (RuntimeException e) {
			fail(e);
		}
	}

	/**
	 * Tło menu (landscape: góry, zorza, planeta) albo ClickGUI (sam kosmos: jądro galaktyki i mgławica). Shader
	 * rysuje do własnej tekstury, a ta trafia do GUI jak zwykły obrazek, więc rozmycie i przyciski menu kładą się
	 * na nią normalnie. Zwraca false, gdy shader nie działa (wtedy zostaje zwykłe tło).
	 */
	public static boolean drawBackdrop(DrawContext context, int width, int height, boolean landscape) {
		if (failed) return false;
		try {
			if (!prepare()) return false;
			Config cfg = PvpTricksMod.config;
			MinecraftClient client = MinecraftClient.getInstance();
			int w = Math.max(1, client.getWindow().getFramebufferWidth());
			int h = Math.max(1, client.getWindow().getFramebufferHeight());
			ensureBackdrop(w, h);
			double t = (System.nanoTime() - START) / 1.0e9;
			long now = System.currentTimeMillis();

			// Niebo kołysze się powoli wokół ujęcia z planetą w lewym górnym rogu (z dala od przycisków menu)
			// i zorzą nad górami.
			float starAngle = (float) Math.toRadians((landscape ? 175.0 : 190.0) + 6.0 * Math.sin(t * MathHelper.TAU / 1200.0));
			Matrix4f stars = new Matrix4f().rotationY(-MathHelper.HALF_PI).rotateX(starAngle);
			Frame f = new Frame();
			stars.transpose(f.toStars);
			f.mode = 2;
			f.night = 1f;
			f.ground = landscape;
			f.planet = cfg.cosmicPlanet;
			f.aurora = landscape && cfg.cosmicAurora;
			f.meteors = landscape && cfg.cosmicMeteors;
			f.meteorBrightness = 1f;
			if (f.meteors && client.world == null) updateMeteors(now, 1f);

			float yaw;
			float pitch;
			if (landscape) {
				yaw = (float) Math.toRadians(-27.0 + 6.0 * Math.sin(t * MathHelper.TAU / 160.0));
				pitch = (float) Math.toRadians(22.0 + 3.0 * Math.sin(t * MathHelper.TAU / 110.0));
			} else {
				Vector3f target = stars.transformDirection(new Vector3f(CosmicBake.GUI_TARGET[0], CosmicBake.GUI_TARGET[1], CosmicBake.GUI_TARGET[2]));
				yaw = (float) (Math.atan2(target.x, -target.z) + Math.toRadians(7.0 * Math.sin(t * MathHelper.TAU / 140.0)));
				pitch = (float) (Math.asin(MathHelper.clamp(target.y, -1f, 1f)) + Math.toRadians(4.0 * Math.sin(t * MathHelper.TAU / 95.0)));
			}
			float cp = MathHelper.cos(pitch);
			Matrix4f view = new Matrix4f().lookAt(0f, 0f, 0f, MathHelper.sin(yaw) * cp, MathHelper.sin(pitch), -MathHelper.cos(yaw) * cp, 0f, 1f, 0f);
			// Odwrócone Y: tekstura renderu ma wiersz 0 na dole, a GUI rysuje ją od góry.
			Matrix4f projection = new Matrix4f().scale(1f, -1f, 1f).perspective((float) Math.toRadians(65.0), w / (float) h, 0.05f, 100f);

			RenderSystem.backupProjectionMatrix();
			try {
				RenderSystem.setProjectionMatrix(backdropProjection.set(projection), ProjectionType.PERSPECTIVE);
				draw(BACKDROP_PIPELINE, backdropInfo, f, view, backdrop.getGlTextureView(), null);
			} finally {
				RenderSystem.restoreProjectionMatrix();
			}
			int tint = landscape ? 0xFFFFFFFF : 0xF0FFFFFF;
			context.drawTexture(RenderPipelines.GUI_TEXTURED, BACKDROP_ID, 0, 0, 0f, 0f, width, height, width, height, tint);
			return true;
		} catch (RuntimeException e) {
			fail(e);
			return false;
		}
	}

	/** Czy shader się wyłączył po błędzie (dla testu w grze). */
	public static boolean broken() {
		return failed;
	}

	/** Czy kosmiczne menu działa (logo Shake zamiast napisu Minecraft tylko razem z tłem). */
	/**
	 * Przy pasku smoka gra daje gęstą mgłę i w ogóle pomija niebo (GameRenderer.renderWorld), więc w czasie walki
	 * czarnej dziury by nie było. Wtedy niebo i tak się rysuje; dalekie wyspy giną we mgle jak w zwykłej grze.
	 */
	public static boolean forcesEndSky() {
		Config cfg = PvpTricksMod.config;
		MinecraftClient client = MinecraftClient.getInstance();
		return cfg.cosmicSky && cfg.cosmicEndHole && !failed && client.world != null
				&& client.world.getDimension().skybox() == DimensionType.Skybox.END;
	}

	public static boolean menuActive() {
		return PvpTricksMod.config.menuCosmic && !failed;
	}

	private static void fail(RuntimeException e) {
		// Gdy sterownik albo inny mod nie przyjmie warstwy, niebo zostaje zwykłe zamiast crasha.
		failed = true;
		PvpTricksMod.LOGGER.warn("Kosmiczne niebo wyłączone: {}", e.toString());
	}

	/** Kierunek słońca albo księżyca gry (kąt jak w SkyRendering.renderCelestialBodies) w układzie gwiazd. */
	private static void celestial(Matrix4f toStars, float angle, Vector3f out) {
		new Matrix4f().rotationY(-MathHelper.HALF_PI).rotateX(angle).transformDirection(out.set(0f, 1f, 0f));
		toStars.transformDirection(out).normalize();
	}

	private static void draw(RenderPipeline pipeline, MappableRingBuffer ring, Frame f, Matrix4f modelView,
			GpuTextureView color, GpuTextureView depth) {
		long now = System.currentTimeMillis();
		double seconds = (System.nanoTime() - START) / 1.0e9;
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		GpuBuffer ubo = ring.getBlocking();
		try (GpuBuffer.MappedView view = encoder.mapBuffer(ubo, false, true)) {
			writeInfo(Std140Builder.intoBuffer(view.data()), f, now, seconds);
		}

		GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
				.write(modelView, new Vector4f(1f, 1f, 1f, 1f), new Vector3f(), new Matrix4f());
		RenderSystem.ShapeIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
		GpuBuffer indexBuffer = indices.getIndexBuffer(36);
		try (RenderPass pass = depth != null
				? encoder.createRenderPass(() -> "Shake cosmic sky", color, OptionalInt.empty(), depth, OptionalDouble.empty())
				: encoder.createRenderPass(() -> "Shake cosmic backdrop", color, OptionalInt.empty())) {
			pass.setPipeline(pipeline);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", transforms);
			pass.setUniform("CosmicInfo", ubo);
			pass.bindTexture("Sampler0", milkyWayView, RenderSystem.getSamplerCache()
					.get(AddressMode.REPEAT, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, false));
			pass.bindTexture("Sampler1", noiseView, RenderSystem.getSamplerCache().getRepeated(FilterMode.LINEAR));
			pass.setVertexBuffer(0, cube);
			pass.setIndexBuffer(indexBuffer, indices.getIndexType());
			pass.drawIndexed(0, 0, 36, 1);
		}
		ring.rotate();
	}

	private static void writeInfo(Std140Builder b, Frame f, long now, double seconds) {
		Config cfg = PvpTricksMod.config;
		float ready = uploaded ? MathHelper.clamp((now - readyAt) / 2000f, 0f, 1f) : 0f;
		b.putMat4f(f.toStars);
		b.putVec4((float) (seconds % 3600.0), f.night, cfg.cosmicTwinkle ? 1f : 0f, ready);
		// Przesunięcia zorzy i obrót planety zawijają się co pełny okres tekstury szumu, więc bez skoków.
		b.putVec4((float) (seconds * 0.0015 % 1.0), (float) (seconds * 0.004 % 1.0), cfg.cosmicNebulae ? 1f : 0f, 1f);
		b.putVec4(f.planet ? 1f : 0f, f.aurora ? 1f : 0f, f.mode, f.ground ? 1f : 0f);
		b.putVec4(f.sun.x, f.sun.y, f.sun.z, 0f);
		b.putVec4(f.moon.x, f.moon.y, f.moon.z, f.moonRadius);
		b.putVec4(f.moonPhase, f.moonVisible, f.day, 0f);
		putDir(b, f.galCenter, 0f);
		putDir(b, f.galNormal, 0f);
		putDir(b, CosmicBake.PLANET_DIR, CosmicBake.PLANET_RADIUS);
		putDir(b, CosmicBake.PLANET_AXIS, 0f);
		putDir(b, CosmicBake.HOLE_DIR, CosmicBake.HOLE_DISTANCE);
		putDir(b, CosmicBake.HOLE_DISK, 0f);
		b.putVec4(f.flash.x, f.flash.y, f.flash.z, f.flashIntensity);
		for (int c : accents(seconds)) {
			b.putVec4(ColorHelper.getRed(c) / 255f, ColorHelper.getGreen(c) / 255f, ColorHelper.getBlue(c) / 255f, 1f);
		}
		putMeteors(b, now, f.meteors ? f.meteorBrightness : 0f);
	}

	private static void putDir(Std140Builder b, float[] d, float w) {
		b.putVec4(d[0], d[1], d[2], w);
	}

	/** Tekstura tła menu w rozmiarze okna; przy zmianie rozmiaru tworzona od nowa. */
	private static void ensureBackdrop(int w, int h) {
		if (backdropInfo == null) {
			backdropInfo = new MappableRingBuffer(() -> "Shake cosmic backdrop UBO", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, UBO_SIZE);
			backdropProjection = new RawProjectionMatrix("Shake cosmic backdrop");
		}
		if (backdrop == null) {
			backdrop = new BackdropTexture();
			MinecraftClient.getInstance().getTextureManager().registerTexture(BACKDROP_ID, backdrop);
		}
		// Bez getGlTextureView(): przed pierwszym set() rzuca wyjątek zamiast zwrócić null. Szerokość 0 = jeszcze nie ma.
		if (backdrop.width != w || backdrop.height != h) {
			GpuDevice device = RenderSystem.getDevice();
			GpuTexture texture = device.createTexture(() -> "Shake cosmic backdrop",
					GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, w, h, 1, 1);
			backdrop.set(texture, device.createTextureView(texture), w, h);
		}
	}

	/** Raz: sprawdza shader, tworzy bufory i tekstury, a gdy wątek w tle skończy, wgrywa wypieczone dane. */
	private static boolean prepare() {
		GpuDevice device = RenderSystem.getDevice();
		if (!checked) {
			// Menu rysuje się też pod ekranem ładowania zasobów, kiedy shadery mogą być w połowie wczytane:
			// wtedy kolejna próba za chwilę, a wyłączenie na stałe dopiero po trzech nieudanych.
			long now = System.currentTimeMillis();
			if (now < nextCompileCheck) return false;
			if (!device.precompilePipeline(PIPELINE).isValid() || !device.precompilePipeline(BACKDROP_PIPELINE).isValid()) {
				nextCompileCheck = now + 5000;
				if (++compileFailures >= 3) {
					failed = true;
					PvpTricksMod.LOGGER.warn("Kosmiczne niebo wyłączone: shader cosmic_sky się nie skompilował");
				}
				return false;
			}
			checked = true;
		}
		if (cube == null) cube = buildCube();
		if (info == null) info = new MappableRingBuffer(() -> "Shake cosmic sky UBO", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, UBO_SIZE);
		if (milkyWayTexture == null) {
			int usage = GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST;
			milkyWayTexture = device.createTexture(() -> "Shake milky way", usage, TextureFormat.RGBA8, CosmicBake.MW_W, CosmicBake.MW_H, 1, 1);
			noiseTexture = device.createTexture(() -> "Shake sky noise", usage, TextureFormat.RGBA8, CosmicBake.NOISE, CosmicBake.NOISE, 1, 1);
			milkyWayView = device.createTextureView(milkyWayTexture);
			noiseView = device.createTextureView(noiseTexture);
		}
		if (!bakeStarted) {
			bakeStarted = true;
			Thread thread = new Thread(() -> {
				try {
					ByteBuffer noise = CosmicBake.noiseTexture();
					baked = new ByteBuffer[] {CosmicBake.milkyWay(), noise};
				} catch (Throwable e) {
					PvpTricksMod.LOGGER.warn("Kosmiczne niebo: nie udało się policzyć Drogi Mlecznej: {}", e.toString());
				}
			}, "Shake sky bake");
			thread.setDaemon(true);
			thread.setPriority(Thread.MIN_PRIORITY);
			thread.start();
		}
		ByteBuffer[] data = baked;
		if (!uploaded && data != null) {
			CommandEncoder encoder = device.createCommandEncoder();
			encoder.writeToTexture(milkyWayTexture, data[0], NativeImage.Format.RGBA, 0, 0, 0, 0, CosmicBake.MW_W, CosmicBake.MW_H);
			encoder.writeToTexture(noiseTexture, data[1], NativeImage.Format.RGBA, 0, 0, 0, 0, CosmicBake.NOISE, CosmicBake.NOISE);
			baked = null;
			uploaded = true;
			readyAt = System.currentTimeMillis();
		}
		return true;
	}

	/** Sześcian wokół kamery; kierunek każdego piksela liczy shader, więc wystarczy 6 ścian. */
	private static GpuBuffer buildCube() {
		float s = 40f;
		float[] v = {
				s, -s, -s, s, s, -s, s, s, s, s, -s, s,
				-s, -s, -s, -s, -s, s, -s, s, s, -s, s, -s,
				-s, s, -s, -s, s, s, s, s, s, s, s, -s,
				-s, -s, -s, s, -s, -s, s, -s, s, -s, -s, s,
				-s, -s, s, s, -s, s, s, s, s, -s, s, s,
				-s, -s, -s, -s, s, -s, s, s, -s, s, -s, -s};
		try (BufferAllocator allocator = BufferAllocator.fixedSized(VertexFormats.POSITION.getVertexSize() * 24)) {
			BufferBuilder b = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION);
			for (int i = 0; i < v.length; i += 3) b.vertex(v[i], v[i + 1], v[i + 2]);
			try (BuiltBuffer built = b.end()) {
				return RenderSystem.getDevice().createBuffer(() -> "Shake cosmic sky cube", GpuBuffer.USAGE_VERTEX, built.getBuffer());
			}
		}
	}

	/** Barwy mgławic, planety i zorzy: dwa końce akcentu i kolor dopełniający na środki mgławic. */
	private static int[] accents(double seconds) {
		Config.GuiAccent a = PvpTricksMod.config.guiAccent;
		if (a == Config.GuiAccent.RAINBOW) {
			float hue = (float) (seconds * 0.01 % 1.0);
			return new int[] {MathHelper.hsvToRgb(hue, 0.75f, 1f), MathHelper.hsvToRgb((hue + 0.12f) % 1f, 0.65f, 1f),
					MathHelper.hsvToRgb((hue + 0.5f) % 1f, 0.6f, 1f)};
		}
		int third = switch (a) {
			case BLUE -> 0xFF6FB4;
			case MINT -> 0x9A6BFF;
			case GREEN -> 0x3F8BFF;
			case RED -> 0x3FB0FF;
			case PINK -> 0x3FD8FF;
			default -> 0x40C8FF;
		};
		return new int[] {a.from & 0xFFFFFF, a.to & 0xFFFFFF, third};
	}

	// ------------------------------------------------------------------ spadające gwiazdy

	/** Rzadkie meteory, czasem rój z jednego punktu nieba. Rysuje je shader, tu tylko ich tor. */
	private static void updateMeteors(long now, float v) {
		Config cfg = PvpTricksMod.config;
		METEORS.removeIf(m -> now - m.born > m.life);
		if (!cfg.cosmicMeteors || v < 0.4f) {
			METEORS.clear();
			showerLeft = 0;
			nextMeteor = now + 4000 + RANDOM.nextInt(8000);
			return;
		}
		if (showerLeft > 0 && now >= nextShowerMeteor) {
			showerLeft--;
			nextShowerMeteor = now + 250 + RANDOM.nextInt(900);
			spawn(now, radiant);
		}
		if (now >= nextMeteor) {
			nextMeteor = now + 12_000 + RANDOM.nextInt(23_000);
			if (RANDOM.nextFloat() < 0.15f) {
				radiant = horizonDir(0.7f + RANDOM.nextFloat() * 0.6f);
				showerLeft = 4 + RANDOM.nextInt(5);
				nextShowerMeteor = now;
			} else {
				spawn(now, null);
			}
		}
	}

	private static Vector3f horizonDir(float altitude) {
		float az = RANDOM.nextFloat() * MathHelper.TAU;
		float c = MathHelper.cos(altitude);
		return new Vector3f(MathHelper.sin(az) * c, MathHelper.sin(altitude), -MathHelper.cos(az) * c);
	}

	private static void spawn(long now, Vector3f from) {
		if (METEORS.size() >= METEOR_SLOTS) return;
		Vector3f start;
		Vector3f dir;
		if (from == null) {
			start = horizonDir(0.35f + RANDOM.nextFloat() * 0.6f);
			Vector3f side = new Vector3f(start).cross(0f, 1f, 0f).normalize().mul(RANDOM.nextBoolean() ? 1f : -1f);
			dir = side.add(0f, -0.3f - RANDOM.nextFloat() * 0.6f, 0f);
		} else {
			// Rój: meteory startują wokół radiantu i lecą od niego na zewnątrz.
			Vector3f off = new Vector3f(RANDOM.nextFloat() - 0.5f, RANDOM.nextFloat() - 0.5f, RANDOM.nextFloat() - 0.5f);
			off.sub(new Vector3f(from).mul(off.dot(from))).normalize();
			float ang = 0.12f + RANDOM.nextFloat() * 0.4f;
			start = new Vector3f(from).mul(MathHelper.cos(ang)).add(off.mul(MathHelper.sin(ang))).normalize();
			if (start.y < 0.15f) return;
			dir = new Vector3f(start).mul(start.dot(from)).sub(from);
		}
		dir.sub(new Vector3f(start).mul(dir.dot(start))).normalize();
		METEORS.add(new Meteor(start, dir, now, 650 + RANDOM.nextInt(700), 0.35f + RANDOM.nextFloat() * 0.35f,
				0.09f + RANDOM.nextFloat() * 0.1f, 0.8f + RANDOM.nextFloat() * 0.7f, 0.0013f + RANDOM.nextFloat() * 0.0009f));
	}

	private static void putMeteors(Std140Builder b, long now, float v) {
		if (v <= 0f) {
			for (int i = 0; i < METEOR_SLOTS * 3; i++) b.putVec4(0f, 0f, 0f, 0f);
			return;
		}
		int written = 0;
		for (Meteor m : METEORS) {
			float age = (now - m.born) / 1000f;
			float k = age * 1000f / m.life;
			float s = m.speed * age;
			// Rozbłysk pod koniec lotu, potem szybkie zgaśnięcie.
			float flare = 1f + 0.6f * (float) Math.exp(-Math.pow((k - 0.72f) / 0.08f, 2));
			float env = smooth(k / 0.12f) * (1f - smooth((k - 0.7f) / 0.3f)) * flare;
			b.putVec4(m.start.x, m.start.y, m.start.z, s);
			b.putVec4(m.dir.x, m.dir.y, m.dir.z, Math.min(s, m.tail));
			b.putVec4(m.peak * env * v, m.width, 0f, 0f);
			written++;
		}
		for (; written < METEOR_SLOTS; written++) {
			b.putVec4(0f, 0f, 0f, 0f);
			b.putVec4(0f, 0f, 0f, 0f);
			b.putVec4(0f, 0f, 0f, 0f);
		}
	}

	private static float smooth(float x) {
		float t = MathHelper.clamp(x, 0f, 1f);
		return t * t * (3f - 2f * t);
	}
}
