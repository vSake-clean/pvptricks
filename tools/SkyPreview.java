// Podgląd shadera kosmicznego nieba bez gry: kompiluje assets/pvptricks/shaders/core/cosmic_sky.* na Mesa
// (llvmpipe pod Xvfb) i zapisuje PNG z kilku ujęć (niebo, księżyc, End, tło menu) oraz mw_texture.png.
// Klasy: LWJGL 3.3.3 (lwjgl, glfw, opengl, stb + natives-linux) i JOML z ~/.gradle/caches; include'y gry
// (assets/minecraft/shaders/include) wypakowane z jara Minecrafta.
//   javac -d out -cp "$CP" tools/SkyPreview.java src/main/java/pl/vsake/pvptricks/CosmicBake.java
//   xvfb-run -a java -cp "out:$CP" SkyPreview <katalog cosmic_sky> <katalog include> <katalog wyjścia> [ujęcia po przecinku]
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.stb.STBImageWrite;
import pl.vsake.pvptricks.CosmicBake;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.lwjgl.opengl.GL33.*;

/** Offline preview of the cosmic sky shader (Mesa under Xvfb). */
public class SkyPreview {
	/** One shot: camera, sky time and toggles. */
	static final class View {
		final String name;
		final float yaw, pitch, fov;
		float starAngle = 180f, night = 1f;
		int accent, mode, moonPhase = -1;
		boolean meteor, aurora = true, ground, lookMoon, lookStar;
		float[] look;

		View(String name, float yaw, float pitch, float fov) {
			this.name = name;
			this.yaw = yaw;
			this.pitch = pitch;
			this.fov = fov;
		}

		View star(float a) { starAngle = a; return this; }
		View night(float n) { night = n; return this; }
		View accent(int a) { accent = a; return this; }
		View mode(int m) { mode = m; return this; }
		View moon(int phase) { moonPhase = phase; return this; }
		View meteor() { meteor = true; return this; }
		View aurora(boolean a) { aurora = a; return this; }
		View ground() { ground = true; return this; }
		View lookMoon() { lookMoon = true; return this; }
		View look(float[] d, boolean starSpace) { look = d; lookStar = starSpace; return this; }
	}

	static final int W = 1280, H = 720;
	static Path shaderDir, includeDir;

	static String load(Path p) throws Exception {
		String src = Files.readString(p);
		Matcher m = Pattern.compile("#moj_import <minecraft:([a-z_]+\\.glsl)>").matcher(src);
		StringBuilder sb = new StringBuilder();
		while (m.find()) {
			String inc = Files.readString(includeDir.resolve(m.group(1))).replaceFirst("#version 330", "");
			m.appendReplacement(sb, Matcher.quoteReplacement(inc));
		}
		m.appendTail(sb);
		return sb.toString();
	}

	static int compile(int type, String src, String name) {
		int s = glCreateShader(type);
		glShaderSource(s, src);
		glCompileShader(s);
		if (glGetShaderi(s, GL_COMPILE_STATUS) == 0) throw new RuntimeException(name + ":\n" + glGetShaderInfoLog(s));
		String log = glGetShaderInfoLog(s);
		if (!log.isBlank()) System.out.println(name + " log: " + log);
		return s;
	}

	static int program(String vs, String fs, String name) {
		int p = glCreateProgram();
		glAttachShader(p, compile(GL_VERTEX_SHADER, vs, name + ".vsh"));
		glAttachShader(p, compile(GL_FRAGMENT_SHADER, fs, name + ".fsh"));
		glBindAttribLocation(p, 0, "Position");
		glLinkProgram(p);
		if (glGetProgrami(p, GL_LINK_STATUS) == 0) throw new RuntimeException(name + " link:\n" + glGetProgramInfoLog(p));
		return p;
	}

	static void block(int prog, String name, int binding) {
		int idx = glGetUniformBlockIndex(prog, name);
		if (idx != GL_INVALID_INDEX) glUniformBlockBinding(prog, idx, binding);
	}

	static int ubo(int size) {
		int b = glGenBuffers();
		glBindBuffer(GL_UNIFORM_BUFFER, b);
		glBufferData(GL_UNIFORM_BUFFER, size, GL_DYNAMIC_DRAW);
		return b;
	}

	static void putMat(ByteBuffer b, Matrix4f m) {
		FloatBuffer f = BufferUtils.createFloatBuffer(16);
		m.get(f);
		for (int i = 0; i < 16; i++) b.putFloat(f.get(i));
	}

	static void v4(ByteBuffer b, float x, float y, float z, float w) {
		b.putFloat(x).putFloat(y).putFloat(z).putFloat(w);
	}

	static void v4(ByteBuffer b, float[] a, float w) {
		v4(b, a[0], a[1], a[2], w);
	}

	static float[] rgb(int c) {
		return new float[] {((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f};
	}

	public static void main(String[] args) throws Exception {
		shaderDir = Path.of(args[0]);
		includeDir = Path.of(args[1]);
		Path outDir = Path.of(args[2]);
		String only = args.length > 3 ? args[3] : "";

		if (!GLFW.glfwInit()) throw new IllegalStateException("glfw");
		GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
		GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 3);
		GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
		long win = GLFW.glfwCreateWindow(64, 64, "sky", 0, 0);
		if (win == 0) throw new IllegalStateException("window");
		GLFW.glfwMakeContextCurrent(win);
		GL.createCapabilities();
		System.out.println("GL: " + glGetString(GL_RENDERER) + " / " + glGetString(GL_VERSION));

		int sky = program(load(shaderDir.resolve("cosmic_sky.vsh")), load(shaderDir.resolve("cosmic_sky.fsh")), "cosmic_sky");
		String bgv = "#version 330\nuniform mat4 VP;\nin vec3 Position;\nout vec3 p;\nvoid main(){gl_Position=VP*vec4(Position,1.0);p=Position;}";
		String bgf = "#version 330\nin vec3 p;\nout vec4 o;\nuniform vec3 Top;\nvoid main(){vec3 d=normalize(p);"
				+ "vec3 fog=vec3(0.045,0.05,0.075);vec3 c=mix(fog,Top,smoothstep(-0.02,0.45,d.y));"
				+ "float az=atan(d.x,-d.z);if(d.y<0.035+0.018*sin(az*9.0)+0.01*sin(az*23.0))c=vec3(0.01,0.012,0.01);o=vec4(c,1.0);}";
		int bg = program(bgv, bgf, "bg");
		block(sky, "DynamicTransforms", 0);
		block(sky, "Projection", 1);
		block(sky, "CosmicInfo", 2);

		long t0 = System.nanoTime();
		ByteBuffer mwData = CosmicBake.milkyWay();
		long t1 = System.nanoTime();
		ByteBuffer noiseData = CosmicBake.noiseTexture();
		long t2 = System.nanoTime();
		System.out.printf("bake: milky way %.2f s, noise %.2f s%n", (t1 - t0) / 1e9, (t2 - t1) / 1e9);

		int mwTex = glGenTextures();
		glBindTexture(GL_TEXTURE_2D, mwTex);
		glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, CosmicBake.MW_W, CosmicBake.MW_H, 0, GL_RGBA, GL_UNSIGNED_BYTE, mwData);
		glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
		glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
		glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
		glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
		int noiseTex = glGenTextures();
		glBindTexture(GL_TEXTURE_2D, noiseTex);
		glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, CosmicBake.NOISE, CosmicBake.NOISE, 0, GL_RGBA, GL_UNSIGNED_BYTE, noiseData);
		glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
		glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
		glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
		glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);

		// Texture dump of the baked Milky Way (decoded, RGB = glow, dust, nebula).
		ByteBuffer dump = BufferUtils.createByteBuffer(CosmicBake.MW_W * CosmicBake.MW_H * 3);
		for (int i = 0; i < CosmicBake.MW_W * CosmicBake.MW_H; i++) {
			int r = mwData.get(i * 4) & 255, g = mwData.get(i * 4 + 1) & 255, b = mwData.get(i * 4 + 2) & 255, a = mwData.get(i * 4 + 3) & 255;
			float gl = (r / 255f) * (r / 255f), du = (g / 255f) * (g / 255f), n1 = (b / 255f) * (b / 255f), n2 = (a / 255f) * (a / 255f);
			float v = gl * (1 - 0.94f * du);
			dump.put((byte) Math.min(255, Math.round((v * 0.9f + n1 * 0.8f) * 255)));
			dump.put((byte) Math.min(255, Math.round((v * 0.9f + n2 * 0.3f) * 255)));
			dump.put((byte) Math.min(255, Math.round((v * 0.9f + n2 * 0.8f + n1 * 0.3f) * 255)));
		}
		dump.flip();
		STBImageWrite.stbi_flip_vertically_on_write(true);
		STBImageWrite.stbi_write_png(outDir.resolve("mw_texture.png").toString(), CosmicBake.MW_W, CosmicBake.MW_H, 3, dump, CosmicBake.MW_W * 3);

		// Cube around the camera.
		float s = 40f;
		float[] cube = {
				s, -s, -s, s, s, -s, s, s, s, s, -s, s, -s, -s, -s, -s, -s, s, -s, s, s, -s, s, -s,
				-s, s, -s, -s, s, s, s, s, s, s, s, -s, -s, -s, -s, s, -s, -s, s, -s, s, -s, -s, s,
				-s, -s, s, s, -s, s, s, s, s, -s, s, s, -s, -s, -s, -s, s, -s, s, s, -s, s, -s, -s};
		int[] idx = new int[36];
		for (int q = 0; q < 6; q++) {
			int b = q * 4;
			int[] t = {b, b + 1, b + 2, b + 2, b + 3, b};
			System.arraycopy(t, 0, idx, q * 6, 6);
		}
		int vao = glGenVertexArrays();
		glBindVertexArray(vao);
		int vbo = glGenBuffers();
		glBindBuffer(GL_ARRAY_BUFFER, vbo);
		glBufferData(GL_ARRAY_BUFFER, cube, GL_STATIC_DRAW);
		glVertexAttribPointer(0, 3, GL_FLOAT, false, 12, 0);
		glEnableVertexAttribArray(0);
		int ibo = glGenBuffers();
		glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ibo);
		glBufferData(GL_ELEMENT_ARRAY_BUFFER, idx, GL_STATIC_DRAW);

		int fbo = glGenFramebuffers();
		glBindFramebuffer(GL_FRAMEBUFFER, fbo);
		int color = glGenTextures();
		glBindTexture(GL_TEXTURE_2D, color);
		glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, W, H, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
		glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);
		glViewport(0, 0, W, H);

		int dynUbo = ubo(160), projUbo = ubo(64), infoUbo = ubo(608);

		View[] views = {
				new View("zenith", 0f, 89f, 100f).meteor(),
				new View("north", 0f, 18f, 75f),
				new View("northlow", 0f, 8f, 75f),
				new View("northwide", 0f, 25f, 110f).accent(2),
				new View("south", 180f, 35f, 75f).meteor().aurora(false),
				new View("east", 90f, 40f, 75f).aurora(false),
				new View("west", 270f, 40f, 75f).aurora(false),
				new View("planet", 0f, 0f, 30f).look(CosmicBake.PLANET_DIR, true).aurora(false),
				new View("core", 0f, 0f, 55f).look(CosmicBake.GAL_CENTER, true).aurora(false),
				new View("dusk", 270f, 30f, 75f).star(110f).night(0.45f),
				new View("blue", 180f, 35f, 75f).accent(1).aurora(false),
				new View("red", 180f, 35f, 75f).accent(4).aurora(false),
				new View("moonfull", 0f, 0f, 12f).star(220f).moon(0).lookMoon(),
				new View("moonquarter", 0f, 0f, 12f).star(220f).moon(2).lookMoon(),
				new View("mooncrescent", 0f, 0f, 12f).star(220f).moon(5).lookMoon(),
				new View("moonsky", 180f, 30f, 75f).star(220f).moon(1).aurora(false),
				new View("moonday", 0f, 0f, 20f).star(220f).moon(2).lookMoon().night(0f),
				new View("end", 0f, 0f, 75f).mode(1).look(CosmicBake.HOLE_DIR, false),
				new View("endclose", 0f, 0f, 32f).mode(1).look(CosmicBake.HOLE_DIR, false),
				new View("endaway", 180f, 10f, 75f).mode(1),
				new View("endred", 0f, 0f, 75f).mode(1).accent(4).look(CosmicBake.HOLE_DIR, false),
				new View("menu", -27f, 22f, 65f).mode(2).ground().meteor().star(175f),
				new View("menu2", -33f, 19f, 65f).mode(2).ground().star(181f),
				new View("menu3", -21f, 25f, 65f).mode(2).ground().star(169f),
				new View("gui", 0f, 0f, 65f).mode(2).aurora(false).star(190f).look(CosmicBake.GUI_TARGET, true),
		};
		int[][] accents = {{0x6A3DFF, 0xC04BFF}, {0x2F6BFF, 0x3FD0FF}, {0x00C6A0, 0x4BE3FF}, {0x2BD957, 0xB6F23B}, {0xFF3B3B, 0xFF8A3B}, {0xFF4FA3, 0xB05CFF}};

		for (View v : views) {
			String name = v.name;
			if (!only.isEmpty() && !java.util.Arrays.asList(only.split(",")).contains(name)) continue;
			float yaw = (float) Math.toRadians(v.yaw);
			float pitch = (float) Math.toRadians(v.pitch);
			float fov = (float) Math.toRadians(v.fov);
			float starAngle = (float) Math.toRadians(v.starAngle);
			float night = v.night;
			int[] acc = accents[v.accent];
			boolean end = v.mode == 1;

			Matrix4f star = end ? new Matrix4f() : new Matrix4f().rotationY((float) Math.toRadians(-90)).rotateX(starAngle);
			Matrix4f starInv = new Matrix4f(star).invert();
			// In star space the sun is +Y; the moon sits opposite it.
			Vector3f moonStar = new Vector3f(0f, -1f, 0f);
			Vector3f lookDir;
			if (v.lookMoon) {
				lookDir = star.transformDirection(new Vector3f(moonStar));
			} else if (v.look != null) {
				lookDir = v.lookStar ? star.transformDirection(new Vector3f(v.look[0], v.look[1], v.look[2]))
						: new Vector3f(v.look[0], v.look[1], v.look[2]);
			} else {
				lookDir = new Vector3f((float) (Math.sin(yaw) * Math.cos(pitch)), (float) Math.sin(pitch), (float) (-Math.cos(yaw) * Math.cos(pitch)));
			}
			Vector3f up = Math.abs(lookDir.y) > 0.99f ? new Vector3f(0, 0, -1) : new Vector3f(0, 1, 0);
			Matrix4f view = new Matrix4f().lookAt(new Vector3f(), lookDir, up);
			Matrix4f proj = new Matrix4f().perspective(fov, W / (float) H, 0.05f, 1000f);
			Matrix4f vp = new Matrix4f(proj).mul(view);

			ByteBuffer dyn = BufferUtils.createByteBuffer(160).order(ByteOrder.nativeOrder());
			putMat(dyn, view);
			v4(dyn, 1, 1, 1, 1);
			v4(dyn, 0, 0, 0, 0);
			putMat(dyn, new Matrix4f());
			dyn.flip();
			glBindBuffer(GL_UNIFORM_BUFFER, dynUbo);
			glBufferSubData(GL_UNIFORM_BUFFER, 0, dyn);
			ByteBuffer pr = BufferUtils.createByteBuffer(64).order(ByteOrder.nativeOrder());
			putMat(pr, proj);
			pr.flip();
			glBindBuffer(GL_UNIFORM_BUFFER, projUbo);
			glBufferSubData(GL_UNIFORM_BUFFER, 0, pr);

			float[] a0 = rgb(acc[0]), a1 = rgb(acc[1]);
			float[] a2 = {0.25f, 0.75f, 1.0f};
			ByteBuffer info = BufferUtils.createByteBuffer(608).order(ByteOrder.nativeOrder());
			putMat(info, starInv);
			v4(info, 37.5f, night, 1f, 1f);
			v4(info, 0.13f, 0.27f, 1f, 1f);
			v4(info, end ? 0f : 1f, v.aurora && !end ? 1f : 0f, v.mode, v.ground ? 1f : 0f);
			v4(info, 0f, 1f, 0f, 0f);
			v4(info, moonStar.x, moonStar.y, moonStar.z, v.moonPhase >= 0 ? CosmicBake.MOON_RADIUS : 0f);
			v4(info, (float) (Math.max(v.moonPhase, 0) * Math.PI / 4), 1f, 1f - Math.min(night * 2f, 1f), 0f);
			v4(info, end ? CosmicBake.END_GAL_CENTER : CosmicBake.GAL_CENTER, 0f);
			v4(info, end ? CosmicBake.END_GAL_NORMAL : CosmicBake.GAL_NORMAL, 0f);
			v4(info, CosmicBake.PLANET_DIR, CosmicBake.PLANET_RADIUS);
			v4(info, CosmicBake.PLANET_AXIS, 0f);
			v4(info, CosmicBake.HOLE_DIR, CosmicBake.HOLE_DISTANCE);
			v4(info, CosmicBake.HOLE_DISK, 0f);
			v4(info, 0f, 1f, 0f, 0f);
			v4(info, a0, 1f);
			v4(info, a1, 1f);
			v4(info, a2, 1f);
			for (int i = 0; i < 6; i++) {
				if (v.meteor && i == 0) {
					Vector3f A = new Vector3f(lookDir).add(new Vector3f(lookDir).cross(up).normalize().mul(0.25f)).add(0, 0.12f, 0).normalize();
					Vector3f T = new Vector3f(lookDir).cross(up).normalize().negate().add(0, -0.4f, 0);
					T.sub(new Vector3f(A).mul(T.dot(A))).normalize();
					v4(info, A.x, A.y, A.z, 0.3f);
					v4(info, T.x, T.y, T.z, 0.16f);
					v4(info, 1f, 0.0016f, 0, 0);
				} else {
					v4(info, 0, 0, 0, 0);
					v4(info, 0, 0, 0, 0);
					v4(info, 0, 0, 0, 0);
				}
			}
			info.flip();
			glBindBuffer(GL_UNIFORM_BUFFER, infoUbo);
			glBufferSubData(GL_UNIFORM_BUFFER, 0, info);

			// Background: navy night sky with lighter horizon, dark ground.
			glDisable(GL_BLEND);
			glUseProgram(bg);
			FloatBuffer vpb = BufferUtils.createFloatBuffer(16);
			vp.get(vpb);
			glUniformMatrix4fv(glGetUniformLocation(bg, "VP"), false, vpb);
			float k = night;
			glUniform3f(glGetUniformLocation(bg, "Top"), 0.039f * k + 0.2f * (1 - k), 0.063f * k + 0.35f * (1 - k), 0.157f * k + 0.6f * (1 - k));
			glDrawElements(GL_TRIANGLES, 36, GL_UNSIGNED_INT, 0);

			glEnable(GL_BLEND);
			glBlendFuncSeparate(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE);
			glUseProgram(sky);
			glBindBufferBase(GL_UNIFORM_BUFFER, 0, dynUbo);
			glBindBufferBase(GL_UNIFORM_BUFFER, 1, projUbo);
			glBindBufferBase(GL_UNIFORM_BUFFER, 2, infoUbo);
			glActiveTexture(GL_TEXTURE0);
			glBindTexture(GL_TEXTURE_2D, mwTex);
			glUniform1i(glGetUniformLocation(sky, "Sampler0"), 0);
			glActiveTexture(GL_TEXTURE1);
			glBindTexture(GL_TEXTURE_2D, noiseTex);
			glUniform1i(glGetUniformLocation(sky, "Sampler1"), 1);
			long r0 = System.nanoTime();
			glDrawElements(GL_TRIANGLES, 36, GL_UNSIGNED_INT, 0);
			glFinish();
			long r1 = System.nanoTime();

			ByteBuffer pixels = BufferUtils.createByteBuffer(W * H * 4);
			glReadPixels(0, 0, W, H, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
			for (int i = 0; i < W * H; i++) pixels.put(i * 4 + 3, (byte) 255);
			STBImageWrite.stbi_write_png(outDir.resolve(name + ".png").toString(), W, H, 4, pixels, W * 4);
			System.out.printf("%s: %.1f ms (llvmpipe)%n", name, (r1 - r0) / 1e6);
		}
		int err = glGetError();
		if (err != 0) System.out.println("GL error " + err);
		GLFW.glfwTerminate();
	}
}
