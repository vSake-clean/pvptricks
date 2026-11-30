import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.Shaderc;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

/**
 * Kompiluje shadery moda do SPIR-V tak jak Minecraft 26.x (renderpearl GlslCompiler: Vulkan, auto-bind, bez
 * optymalizacji), bez uruchamiania gry. Dołączenia {@code #include <minecraft:x.glsl>} bierze z jara gry.
 *
 * <pre>java -cp lwjgl.jar:lwjgl-natives.jar:lwjgl-shaderc.jar:lwjgl-shaderc-natives.jar tools/ShaderCheck.java MC.jar plik.vsh plik.fsh</pre>
 */
public final class ShaderCheck {
	private static final Pattern INCLUDE = Pattern.compile("(?m)^#include <([a-z0-9_.-]+):([a-z0-9_./-]+)>\\s*$");

	public static void main(String[] args) throws Exception {
		boolean ok = true;
		try (ZipFile mc = new ZipFile(args[0])) {
			for (int i = 1; i < args.length; i++) {
				Path file = Path.of(args[i]);
				String source = expand(mc, Files.readString(file));
				ok &= compile(file.getFileName().toString(), source, file.toString().endsWith(".fsh") ? Shaderc.shaderc_fragment_shader : Shaderc.shaderc_vertex_shader);
			}
		}
		System.exit(ok ? 0 : 1);
	}

	private static String expand(ZipFile mc, String source) throws Exception {
		Matcher m = INCLUDE.matcher(source);
		StringBuilder out = new StringBuilder();
		while (m.find()) {
			var entry = mc.getEntry("assets/" + m.group(1) + "/shaders/include/" + m.group(2));
			if (entry == null) throw new IllegalStateException("Brak dołączenia " + m.group());
			String included = new String(mc.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8);
			m.appendReplacement(out, Matcher.quoteReplacement(included));
		}
		m.appendTail(out);
		return out.toString();
	}

	private static boolean compile(String name, String source, int kind) {
		long compiler = Shaderc.shaderc_compiler_initialize();
		long options = Shaderc.shaderc_compile_options_initialize();
		Shaderc.shaderc_compile_options_set_target_env(options, Shaderc.shaderc_target_env_vulkan, 4202496);
		Shaderc.shaderc_compile_options_set_auto_bind_uniforms(options, true);
		Shaderc.shaderc_compile_options_set_preserve_bindings(options, false);
		Shaderc.shaderc_compile_options_set_optimization_level(options, Shaderc.shaderc_optimization_level_zero);
		ByteBuffer src = MemoryUtil.memUTF8(source, false);
		ByteBuffer fileName = MemoryUtil.memUTF8(name);
		ByteBuffer entry = MemoryUtil.memUTF8("main");
		long result = Shaderc.shaderc_compile_into_spv(compiler, src, kind, fileName, entry, options);
		try {
			if (Shaderc.shaderc_result_get_compilation_status(result) != Shaderc.shaderc_compilation_status_success) {
				System.out.println(name + ": BŁĄD\n" + Shaderc.shaderc_result_get_error_message(result));
				String[] lines = source.split("\n", -1);
				System.out.println("(numery linii po wklejeniu dołączeń; pierwsze linie źródła:)");
				for (int i = 0; i < Math.min(lines.length, 40); i++) System.out.printf("%4d %s%n", i + 1, lines[i]);
				return false;
			}
			long warnings = Shaderc.shaderc_result_get_num_warnings(result);
			System.out.println(name + ": OK, " + Shaderc.shaderc_result_get_length(result) + " bajtów SPIR-V"
					+ (warnings > 0 ? ", ostrzeżenia:\n" + Shaderc.shaderc_result_get_error_message(result) : ""));
			return true;
		} finally {
			Shaderc.shaderc_result_release(result);
			Shaderc.shaderc_compile_options_release(options);
			Shaderc.shaderc_compiler_release(compiler);
			MemoryUtil.memFree(src);
			MemoryUtil.memFree(fileName);
			MemoryUtil.memFree(entry);
		}
	}
}
