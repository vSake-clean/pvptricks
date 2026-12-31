// Podgląd kill effectu bez gry: kompiluje assets/pvptricks/shaders/core/kill_bloom.* na Mesa (llvmpipe pod Xvfb)
// i zapisuje PNG z klatkami efektu nad ziemią z bloków. Include'y gry bierze z jara Minecrafta.
//   javac -d out -cp "$CP" tools/KillPreview.java src/main/java/pl/vsake/pvptricks/KillMesh.java
//   xvfb-run -a java -cp "out:$CP" KillPreview MC.jar <katalog shaderów> plik.png <dzień 0/1> <odległość> <płatki> t1,t2,... [styl 0-4]
// CP: LWJGL 3.3.3 (lwjgl, glfw, opengl, stb + natives-linux) i JOML.
import static org.lwjgl.opengl.GL33.*;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.stb.STBImageWrite;
import pl.vsake.pvptricks.KillMesh;

public class KillPreview {
	static final int W = 640, H = 400;
	static final String GROUND_VS = "#version 330\nlayout(location=0) in vec3 P; uniform mat4 M; out vec3 w; void main(){ w=P; gl_Position=M*vec4(P,1.0); }";
	static final String GROUND_FS = "#version 330\nin vec3 w; uniform float day; uniform vec3 eye; out vec4 c;"
			+ "float h(vec2 p){ return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453); }"
			+ "void main(){ vec2 px=floor((w.xz+w.y*vec2(3.7,1.3))*16.0); float n=h(px)*0.22+h(floor(w.xz))*0.10; vec3 g=mix(vec3(0.33,0.52,0.22),vec3(0.42,0.62,0.29),n*3.0)*(0.8+n);"
			+ " if(w.y>0.01) g=vec3(0.45)*(0.75+n)*(abs(fract(w.x+0.001))<0.003?0.8:1.0); float fog=clamp(length(w-eye)/45.0,0.0,1.0); vec3 sky=mix(vec3(0.02,0.025,0.06),vec3(0.62,0.76,0.98),day);"
			+ " c=vec4(mix(g*mix(0.16,1.0,day),sky,fog*fog),1.0); }";

	static String expand(ZipFile mc, Path file) throws Exception {
		Matcher m = Pattern.compile("(?m)^#include <([a-z0-9_.-]+):([a-z0-9_./-]+)>\\s*$").matcher(Files.readString(file));
		StringBuilder out = new StringBuilder();
		while (m.find()) m.appendReplacement(out, Matcher.quoteReplacement(new String(
				mc.getInputStream(mc.getEntry("assets/" + m.group(1) + "/shaders/include/" + m.group(2))).readAllBytes(), StandardCharsets.UTF_8)));
		return m.appendTail(out).toString();
	}

	static int program(String vs, String fs) {
		int p = glCreateProgram();
		for (int i = 0; i < 2; i++) {
			int s = glCreateShader(i == 0 ? GL_VERTEX_SHADER : GL_FRAGMENT_SHADER);
			glShaderSource(s, i == 0 ? vs : fs);
			glCompileShader(s);
			if (glGetShaderi(s, GL_COMPILE_STATUS) == 0) throw new RuntimeException(glGetShaderInfoLog(s));
			glAttachShader(p, s);
		}
		glLinkProgram(p);
		if (glGetProgrami(p, GL_LINK_STATUS) == 0) throw new RuntimeException(glGetProgramInfoLog(p));
		return p;
	}

	static int ubo(int program, String block, int binding) {
		glUniformBlockBinding(program, glGetUniformBlockIndex(program, block), binding);
		int b = glGenBuffers();
		glBindBuffer(GL_UNIFORM_BUFFER, b);
		glBufferData(GL_UNIFORM_BUFFER, 256, GL_DYNAMIC_DRAW);
		glBindBufferBase(GL_UNIFORM_BUFFER, binding, b);
		return b;
	}

	public static void main(String[] a) throws Exception {
		float day = Float.parseFloat(a[3]), distance = Float.parseFloat(a[4]);
		int petals = Integer.parseInt(a[5]);
		String[] times = a[6].split(",");
		float style = a.length > 7 ? Float.parseFloat(a[7]) : 0;
		int cols = Math.min(4, times.length), rows = (times.length + cols - 1) / cols;
		GLFW.glfwInit();
		GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, 0);
		GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
		GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 3);
		GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
		long window = GLFW.glfwCreateWindow(64, 64, "p", 0, 0);
		GLFW.glfwMakeContextCurrent(window);
		GL.createCapabilities();
		int fbo = glGenFramebuffers(), color = glGenRenderbuffers(), depth = glGenRenderbuffers();
		glBindFramebuffer(GL_FRAMEBUFFER, fbo);
		glBindRenderbuffer(GL_RENDERBUFFER, color);
		glRenderbufferStorage(GL_RENDERBUFFER, GL_RGBA8, W * cols, H * rows);
		glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, color);
		glBindRenderbuffer(GL_RENDERBUFFER, depth);
		glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, W * cols, H * rows);
		glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth);

		int fx;
		try (ZipFile mc = new ZipFile(a[0])) {
			fx = program(expand(mc, Path.of(a[1], "kill_bloom.vsh")), expand(mc, Path.of(a[1], "kill_bloom.fsh")));
		}
		int transforms = ubo(fx, "DynamicTransforms", 0), projection = ubo(fx, "Projection", 1), info = ubo(fx, "KillInfo", 2);
		int ground = program(GROUND_VS, GROUND_FS);

		// Ziemia i jeden blok z boku dla skali.
		float[] g = new float[] {-60, 0, -60, 60, 0, -60, 60, 0, 60, -60, 0, -60, 60, 0, 60, -60, 0, 60};
		float x0 = 2f, x1 = 3f, z0 = -1f, z1 = 0f;
		float[] block = {x0, 0, z1, x1, 0, z1, x1, 1, z1, x0, 0, z1, x1, 1, z1, x0, 1, z1, x0, 0, z0, x0, 0, z1, x0, 1, z1, x0, 0, z0, x0, 1, z1, x0, 1, z0,
				x0, 1, z0, x0, 1, z1, x1, 1, z1, x0, 1, z0, x1, 1, z1, x1, 1, z0};
		int gv = glGenVertexArrays();
		glBindVertexArray(gv);
		glBindBuffer(GL_ARRAY_BUFFER, glGenBuffers());
		float[] all = java.util.Arrays.copyOf(g, g.length + block.length);
		System.arraycopy(block, 0, all, g.length, block.length);
		glBufferData(GL_ARRAY_BUFFER, all, GL_STATIC_DRAW);
		glVertexAttribPointer(0, 3, GL_FLOAT, false, 12, 0);
		glEnableVertexAttribArray(0);

		int fv = glGenVertexArrays();
		glBindVertexArray(fv);
		glBindBuffer(GL_ARRAY_BUFFER, glGenBuffers());
		glBufferData(GL_ARRAY_BUFFER, KillMesh.build(), GL_STATIC_DRAW);
		glVertexAttribPointer(0, 3, GL_FLOAT, false, KillMesh.VERTEX_SIZE, 0);
		glVertexAttribPointer(1, 2, GL_FLOAT, false, KillMesh.VERTEX_SIZE, 12);
		glVertexAttribPointer(2, 4, GL_UNSIGNED_BYTE, true, KillMesh.VERTEX_SIZE, 20);
		for (int i = 0; i < 3; i++) glEnableVertexAttribArray(i);
		int[] idx = new int[KillMesh.QUADS * 6];
		for (int q = 0; q < KillMesh.QUADS; q++) for (int i = 0; i < 6; i++) idx[q * 6 + i] = q * 4 + new int[] {0, 1, 2, 2, 3, 0}[i];
		glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, glGenBuffers());
		glBufferData(GL_ELEMENT_ARRAY_BUFFER, idx, GL_STATIC_DRAW);

		float eyeY = 1.62f;
		Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(70), W / (float) H, 0.05f, 200f);
		Matrix4f view = new Matrix4f().lookAt(0, 0, 0, 0, 0.75f - eyeY, -distance, 0, 1, 0);
		glEnable(GL_DEPTH_TEST);
		glDepthFunc(GL_LEQUAL);
		glClearColor(day > 0.5f ? 0.62f : 0.02f, day > 0.5f ? 0.76f : 0.025f, day > 0.5f ? 0.98f : 0.06f, 1f);
		glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
		long nanos = 0;
		for (int i = 0; i < times.length; i++) {
			glViewport(i % cols * W, (rows - 1 - i / cols) * H, W, H);
			glDisable(GL_BLEND);
			glDepthMask(true);
			glUseProgram(ground);
			glUniformMatrix4fv(glGetUniformLocation(ground, "M"), false, new Matrix4f(proj).mul(view).translate(0, -eyeY, -distance).get(new float[16]));
			glUniform1f(glGetUniformLocation(ground, "day"), day);
			glUniform3f(glGetUniformLocation(ground, "eye"), 0, eyeY, distance);
			glBindVertexArray(gv);
			glDrawArrays(GL_TRIANGLES, 0, all.length / 3);

			glEnable(GL_BLEND);
			glBlendFuncSeparate(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE);
			glDepthMask(false);
			glUseProgram(fx);
			glBindBuffer(GL_UNIFORM_BUFFER, transforms);
			glBufferSubData(GL_UNIFORM_BUFFER, 0, view.get(new float[16]));
			glBindBuffer(GL_UNIFORM_BUFFER, projection);
			glBufferSubData(GL_UNIFORM_BUFFER, 0, proj.get(new float[16]));
			glBindBuffer(GL_UNIFORM_BUFFER, info);
			glBufferSubData(GL_UNIFORM_BUFFER, 0, new float[] {0, 1 - eyeY, -distance, Float.parseFloat(times[i]), -1f, 3.4f, 0.37f, style});
			glBindVertexArray(fv);
			glFinish();
			long t = System.nanoTime();
			glDrawElements(GL_TRIANGLES, (KillMesh.FIXED + petals) * 6, GL_UNSIGNED_INT, 0);
			glFinish();
			nanos += System.nanoTime() - t;
		}
		System.out.printf("GL %s, %.2f ms na klatkę na samym procesorze%n", glGetString(GL_RENDERER), nanos / 1e6 / times.length);
		ByteBuffer px = BufferUtils.createByteBuffer(W * cols * H * rows * 3);
		glPixelStorei(GL_PACK_ALIGNMENT, 1);
		glReadPixels(0, 0, W * cols, H * rows, GL_RGB, GL_UNSIGNED_BYTE, px);
		STBImageWrite.stbi_flip_vertically_on_write(true);
		STBImageWrite.stbi_write_png(a[2], W * cols, H * rows, 3, px, W * cols * 3);
		if (glGetError() != 0) System.out.println("Błąd GL");
	}
}
