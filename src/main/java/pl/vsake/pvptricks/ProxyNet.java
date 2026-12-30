package pl.vsake.pvptricks;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.util.AttributeKey;
import java.net.Authenticator;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.EventLoopGroupHolder;
import pl.vsake.pvptricks.mixin.ConnectionAccessor;

/**
 * Połączenia gry przez proxy SOCKS5, żeby serwer widział IP proxy zamiast twojego. Idą tędy wszystkie trzy drogi,
 * którymi serwer poznaje IP (wejście na serwer, ping na liście serwerów i pobieranie jego paczek), a do tego
 * usługi Mojang: logowanie, skiny i Realms.
 */
public final class ProxyNet {
	private static final AttributeKey<Boolean> PROXIED = AttributeKey.valueOf("pvptricks:proxied");
	/** Cel testu z ekranu ustawień: serwer logowania gry, z którym klient i tak rozmawia. */
	private static final InetSocketAddress TEST_TARGET = InetSocketAddress.createUnresolved("sessionserver.mojang.com", 443);
	/** Adres, pod którym nic nie ma: połączenie kończy się zwykłym błędem sieci zamiast pójść wprost. */
	private static final Proxy BLOCKED = new Proxy(Proxy.Type.SOCKS, new InetSocketAddress(InetAddress.getLoopbackAddress(), 1));
	private static boolean loginInstalled;

	private ProxyNet() {
	}

	/** Zamiast Bootstrap.connect w grze. Sieć lokalna idzie wprost: proxy i tak by do niej nie dotarło. */
	public static ChannelFuture connect(Bootstrap bootstrap, InetAddress address, int port, Operation<ChannelFuture> original) {
		if (!ProxySettings.enabled() || isLocal(address)) return original.call(bootstrap, address, port);
		bootstrap.handler(through(ProxySettings.endpoint(), bootstrap.config().handler()));
		return original.call(bootstrap, address, port);
	}

	private static ChannelHandler through(ProxySettings.Endpoint proxy, ChannelHandler next) {
		return new ChannelInitializer<>() {
			@Override
			protected void initChannel(Channel channel) {
				channel.attr(PROXIED).set(true);
				channel.pipeline().addLast("pvptricks_proxy", new Socks5Handler(proxy)).addLast(next);
			}
		};
	}

	/** Proxy dla zwykłych połączeń Javy: paczek serwera i usług Mojang. Woła je też gra przed startem modów. */
	public static Proxy http(Proxy current) {
		if (!ProxySettings.enabled()) return current;
		ProxySettings.Endpoint proxy = ProxySettings.endpoint();
		if (!proxy.valid()) return BLOCKED;
		installLogin();
		return new Proxy(Proxy.Type.SOCKS, new InetSocketAddress(proxy.host(), proxy.port()));
	}

	/**
	 * Java pyta o login do SOCKS przez wspólny Authenticator; odpowiadamy tylko za nasze proxy. Także pustym
	 * loginem, bo bez odpowiedzi Java wysłałaby proxy nazwę użytkownika z systemu.
	 */
	private static synchronized void installLogin() {
		if (loginInstalled) return;
		loginInstalled = true;
		Authenticator previous = Authenticator.getDefault();
		Authenticator.setDefault(new Authenticator() {
			@Override
			protected PasswordAuthentication getPasswordAuthentication() {
				ProxySettings.Endpoint proxy = ProxySettings.endpoint();
				if ("SOCKS5".equals(getRequestingProtocol()) && getRequestingPort() == proxy.port()
						&& proxy.host().equalsIgnoreCase(getRequestingHost())) {
					return new PasswordAuthentication(utf8(proxy.user()), utf8(proxy.password()).toCharArray());
				}
				return previous == null ? null : previous.requestPasswordAuthenticationInstance(getRequestingHost(), getRequestingSite(),
						getRequestingPort(), getRequestingProtocol(), getRequestingPrompt(), getRequestingScheme(), getRequestingURL(), getRequestorType());
			}
		});
	}

	/** Java wysyła login do SOCKS w ISO-8859-1; tak przepisany tekst wychodzi w UTF-8, jak w {@link Socks5Handler}. */
	private static String utf8(String text) {
		return new String(text.getBytes(StandardCharsets.UTF_8), StandardCharsets.ISO_8859_1);
	}

	static boolean isLocal(InetAddress a) {
		byte[] raw = a.getAddress();
		boolean uniqueLocal = raw.length == 16 && (raw[0] & 0xFE) == 0xFC;
		return a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress() || uniqueLocal;
	}

	/** Czy obecne połączenie z serwerem naprawdę idzie przez proxy (nie: czy jest włączone). */
	public static boolean active(Minecraft client) {
		ClientPacketListener net = client.getConnection();
		Channel channel = net == null ? null : ((ConnectionAccessor) net.getConnection()).pvptricks$channel();
		return channel != null && Boolean.TRUE.equals(channel.attr(PROXIED).get());
	}

	/** Sprawdza proxy połączeniem próbnym; wynik wraca na wątku gry. */
	public static void test(ProxySettings.Endpoint proxy, Consumer<Component> result) {
		Minecraft client = Minecraft.getInstance();
		EventLoopGroupHolder group = EventLoopGroupHolder.remote(false);
		long start = System.nanoTime();
		new Bootstrap().group(group.eventLoopGroup()).channel(group.channelCls()).disableResolver()
				.handler(through(proxy, new ChannelInboundHandlerAdapter()))
				.connect(TEST_TARGET).addListener((ChannelFuture future) -> {
					long ms = (System.nanoTime() - start) / 1_000_000L;
					Component text = future.isSuccess()
							? Component.translatable("pvptricks.proxy.test.ok", ms).withStyle(ChatFormatting.GREEN)
							: Component.literal(String.valueOf(future.cause().getMessage())).withStyle(ChatFormatting.RED);
					future.channel().close();
					client.execute(() -> result.accept(text));
				});
	}
}
