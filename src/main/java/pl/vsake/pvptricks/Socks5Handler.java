package pl.vsake.pvptricks;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.util.ReferenceCountUtil;
import java.net.ConnectException;
import java.net.Inet6Address;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import net.minecraft.network.chat.Component;

/**
 * Klient SOCKS5 (RFC 1928, logowanie RFC 1929) jako pierwszy element kanału Netty. Zamiast z serwerem łączy
 * się z proxy i prosi je o połączenie dalej. Reszta kanału dowiaduje się o połączeniu dopiero wtedy, gdy proxy
 * naprawdę dotarło do serwera. Każdy błąd kończy się zamknięciem kanału: nigdy nie ma próby połączenia wprost.
 */
final class Socks5Handler extends ChannelDuplexHandler {
	private static final int TIMEOUT_SECONDS = 10;

	private enum State { CONNECTING, METHOD, LOGIN, REQUEST, DONE, FAILED }

	private final ProxySettings.Endpoint proxy;
	private State state = State.CONNECTING;
	private InetSocketAddress target;
	private ChannelPromise connected;
	private ScheduledFuture<?> timeout;
	private ByteBuf received = Unpooled.EMPTY_BUFFER;

	Socks5Handler(ProxySettings.Endpoint proxy) {
		this.proxy = proxy;
	}

	@Override
	public void connect(ChannelHandlerContext ctx, SocketAddress remote, SocketAddress local, ChannelPromise promise) {
		connected = promise;
		if (!proxy.valid()) {
			fail(ctx, "pvptricks.proxy.error.address");
			return;
		}
		if (!(remote instanceof InetSocketAddress inet)) {
			fail(ctx, "pvptricks.proxy.error.protocol");
			return;
		}
		target = inet;
		timeout = ctx.executor().schedule(() -> fail(ctx, "pvptricks.proxy.error.timeout"), TIMEOUT_SECONDS, TimeUnit.SECONDS);
		// Zapytanie DNS o adres proxy może potrwać, więc nie na wątku sieci.
		Thread.ofVirtual().name("Shake proxy DNS").start(() -> {
			InetSocketAddress address = new InetSocketAddress(proxy.host(), proxy.port());
			ctx.executor().execute(() -> {
				if (state != State.CONNECTING) return;
				if (address.isUnresolved()) {
					fail(ctx, "pvptricks.proxy.error.host");
					return;
				}
				ctx.connect(address, local, ctx.newPromise().addListener(future -> {
					if (!future.isSuccess()) fail(ctx, "pvptricks.proxy.error.connect");
				}));
			});
		});
	}

	@Override
	public void channelActive(ChannelHandlerContext ctx) {
		if (state != State.CONNECTING) return;
		state = State.METHOD;
		// Wersja 5 i metody: bez logowania, a gdy podano login, także login z hasłem.
		ctx.writeAndFlush(Unpooled.wrappedBuffer(proxy.hasLogin() ? new byte[] {5, 2, 0, 2} : new byte[] {5, 1, 0}));
	}

	@Override
	public void channelRead(ChannelHandlerContext ctx, Object msg) {
		if (state == State.DONE) {
			ctx.fireChannelRead(msg);
			return;
		}
		if (state == State.FAILED || !(msg instanceof ByteBuf in)) {
			ReferenceCountUtil.release(msg);
			return;
		}
		ByteBuf joined = ctx.alloc().buffer(received.readableBytes() + in.readableBytes());
		joined.writeBytes(received).writeBytes(in);
		received.release();
		in.release();
		received = joined;
		while (step(ctx)) {
			// Kolejna odpowiedź proxy mogła przyjść w tym samym pakiecie.
		}
	}

	/** Obsługuje jedną pełną odpowiedź proxy. Zwraca false, gdy trzeba czekać na dane albo to już koniec. */
	private boolean step(ChannelHandlerContext ctx) {
		int size = received.readableBytes();
		int at = received.readerIndex();
		switch (state) {
			case METHOD -> {
				if (size < 2) return false;
				if (received.readByte() != 5) return fail(ctx, "pvptricks.proxy.error.protocol");
				int method = received.readUnsignedByte();
				if (method == 0) {
					request(ctx);
				} else if (method == 2 && proxy.hasLogin()) {
					login(ctx);
				} else {
					return fail(ctx, "pvptricks.proxy.error.login.required");
				}
				return state != State.FAILED;
			}
			case LOGIN -> {
				if (size < 2) return false;
				received.skipBytes(1);
				if (received.readByte() != 0) return fail(ctx, "pvptricks.proxy.error.login");
				request(ctx);
				return state != State.FAILED;
			}
			case REQUEST -> {
				if (size < 5) return false;
				if (received.getByte(at) != 5) return fail(ctx, "pvptricks.proxy.error.protocol");
				int code = received.getUnsignedByte(at + 1);
				if (code != 0) {
					return fail(ctx, switch (code) {
						case 2 -> "pvptricks.proxy.error.forbidden";
						case 3, 4, 5, 6 -> "pvptricks.proxy.error.server";
						default -> "pvptricks.proxy.error.refused";
					});
				}
				int address = switch (received.getByte(at + 3)) {
					case 1 -> 4;
					case 4 -> 16;
					case 3 -> 1 + received.getUnsignedByte(at + 4);
					default -> -1;
				};
				if (address < 0) return fail(ctx, "pvptricks.proxy.error.protocol");
				if (size < 4 + address + 2) return false;
				received.skipBytes(4 + address + 2);
				done(ctx);
				return false;
			}
			default -> {
				return false;
			}
		}
	}

	private void login(ChannelHandlerContext ctx) {
		byte[] user = proxy.user().getBytes(StandardCharsets.UTF_8);
		byte[] password = proxy.password().getBytes(StandardCharsets.UTF_8);
		if (user.length > 255 || password.length > 255) {
			fail(ctx, "pvptricks.proxy.error.login");
			return;
		}
		state = State.LOGIN;
		ByteBuf out = ctx.alloc().buffer(3 + user.length + password.length);
		out.writeByte(1).writeByte(user.length).writeBytes(user).writeByte(password.length).writeBytes(password);
		ctx.writeAndFlush(out);
	}

	private void request(ChannelHandlerContext ctx) {
		state = State.REQUEST;
		ByteBuf out = ctx.alloc().buffer(32);
		out.writeByte(5).writeByte(1).writeByte(0);
		if (target.isUnresolved()) {
			byte[] host = target.getHostString().getBytes(StandardCharsets.US_ASCII);
			out.writeByte(3).writeByte(host.length).writeBytes(host);
		} else {
			out.writeByte(target.getAddress() instanceof Inet6Address ? 4 : 1).writeBytes(target.getAddress().getAddress());
		}
		out.writeShort(target.getPort());
		ctx.writeAndFlush(out);
	}

	private void done(ChannelHandlerContext ctx) {
		timeout.cancel(false);
		if (!connected.setUncancellable()) {
			// Gracz anulował łączenie.
			state = State.FAILED;
			ctx.close();
			return;
		}
		state = State.DONE;
		// Najpierw kanał, potem wynik: gra czekająca na wynik od razu sprawdza, czy ma już kanał, i bez niego
		// porzuca ping na liście serwerów.
		ctx.fireChannelActive();
		connected.trySuccess();
		if (received.isReadable()) {
			ByteBuf rest = received;
			received = Unpooled.EMPTY_BUFFER;
			ctx.fireChannelRead(rest);
			ctx.fireChannelReadComplete();
		}
	}

	/** Zawsze zwraca false, żeby dało się nim zakończyć {@link #step}. */
	private boolean fail(ChannelHandlerContext ctx, String messageKey) {
		if (state == State.DONE || state == State.FAILED) return false;
		state = State.FAILED;
		if (timeout != null) timeout.cancel(false);
		connected.tryFailure(new ConnectException(Component.translatable(messageKey).getString()));
		ctx.close();
		return false;
	}

	@Override
	public void channelInactive(ChannelHandlerContext ctx) {
		if (state == State.DONE) ctx.fireChannelInactive();
		else fail(ctx, "pvptricks.proxy.error.closed");
	}

	@Override
	public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
		if (state == State.DONE) ctx.fireExceptionCaught(cause);
		else fail(ctx, "pvptricks.proxy.error.closed");
	}

	@Override
	public void handlerRemoved(ChannelHandlerContext ctx) {
		received.release();
		received = Unpooled.EMPTY_BUFFER;
	}
}
