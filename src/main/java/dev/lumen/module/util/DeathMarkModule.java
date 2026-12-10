package dev.lumen.module.util;

import dev.lumen.config.ConfigManager;
import dev.lumen.hud.Notifications;
import dev.lumen.i18n.Lang;
import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.module.ModuleManager;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.SliderSetting;
import dev.lumen.setting.WaypointsSetting.Waypoint;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.phys.Vec3;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Умер — на месте гибели метка «Смерть ЧЧ:ММ» (видна сквозь стены через Waypoints) и всплывашка
 * с координатами. Метки обычные: их видно в списке Waypoints, можно удалить руками.
 */
public class DeathMarkModule extends Module {
	/** Свои метки узнаём по имени: «Смерть 14:32» (рус/укр) или «Death 14:32». */
	private static final Pattern OURS = Pattern.compile("^(Смерть|Death) \\d{1,2}:\\d{2}$");
	private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");
	/** Ближе стольки блоков к метке — «дошёл». */
	private static final double REACHED = 4;
	/** Метку только что поставили — не убираем, даже если стоим рядом (умер на спавне). */
	private static final long GRACE = 15_000;

	public final SliderSetting keep = add(new SliderSetting("Сколько хранить", 3, 1, 10, 1)
			.describe("Сколько последних мест смерти держать метками на этом сервере. Старые удаляются сами."));
	public final BoolSetting chat = add(new BoolSetting("Координаты в чат", true)
			.describe("Пишет координаты места смерти в чат — видишь только ты. Клик по ним копирует."));
	public final BoolSetting autoRemove = add(new BoolSetting("Убрать, когда дошёл", true)
			.describe("Метка пропадает, когда подходишь к ней ближе 4 блоков: лут подобран — метка больше не нужна."));

	private boolean dead;
	/** Когда поставили метку (для «дошёл» — не сразу). */
	final Map<Waypoint, Long> placedAt = new IdentityHashMap<>();
	/** Последняя поставленная метка (для теста). */
	Waypoint last;

	public DeathMarkModule() {
		super("DeathMark", "Метка на месте смерти", Category.CLIENT);
		about("Умер — на месте гибели появляется метка «Смерть» (видно сквозь стены, нужен включённый Waypoints) "
				+ "и всплывашка с координатами. Удобно бежать за лутом.");
		setEnabledSilently(true);
	}

	@Override
	public void onTick() {
		boolean nowDead = mc.player.isDeadOrDying() || mc.screen instanceof DeathScreen;
		if (nowDead && !dead) onDeath(mc.player.position());
		dead = nowDead;
		if (autoRemove.isOn() && !dead) removeReached();
	}

	void onDeath(Vec3 at) {
		WaypointsModule wm = ModuleManager.get(WaypointsModule.class);
		String server = WaypointsModule.serverKey();
		BlockPos p = BlockPos.containing(at);
		// старые свои метки этого сервера — оставляем keep-1 последних
		List<Waypoint> mine = new ArrayList<>();
		for (Waypoint w : wm.points.list()) if (!w.isTemporary() && w.server.equals(server) && OURS.matcher(w.name).matches()) mine.add(w);
		int extra = mine.size() - (keep.getInt() - 1);
		for (int i = 0; i < extra; i++) {
			wm.points.remove(mine.get(i));
			placedAt.remove(mine.get(i));
		}
		Waypoint w = new Waypoint();
		w.server = server;
		w.dim = WaypointsModule.dimKey();
		w.name = Lang.tr("Смерть") + " " + LocalTime.now().format(HM); // «Смерть»/«Death» — OURS узнаёт оба
		w.x = String.valueOf(p.getX());
		w.y = String.valueOf(p.getY());
		w.z = String.valueOf(p.getZ());
		if (!wm.points.canAdd()) return;
		wm.points.add(w);
		placedAt.put(w, System.currentTimeMillis());
		last = w;
		ConfigManager.saveLater();

		String xyz = p.getX() + " " + p.getY() + " " + p.getZ();
		Notifications.push("Смерть", xyz + (wm.isEnabled() ? "" : " · включи Waypoints, чтобы видеть метку"), false);
		if (chat.isOn()) {
			Component coords = Component.literal("[" + xyz + "]").withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true)
					.withClickEvent(new ClickEvent.CopyToClipboard(xyz))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal(Lang.tr("Скопировать")))));
			mc.gui.getChat().addMessage(Component.literal(Lang.tr("Lumen · место смерти:") + " ").withStyle(ChatFormatting.GRAY).append(coords));
		}
	}

	/** Дошёл до своей метки — лут подобран, метку убираем. */
	private void removeReached() {
		WaypointsModule wm = ModuleManager.get(WaypointsModule.class);
		String server = WaypointsModule.serverKey(), dim = WaypointsModule.dimKey();
		Vec3 me = mc.player.position();
		long now = System.currentTimeMillis();
		boolean changed = wm.points.list().removeIf(w -> {
			if (w.isTemporary() || !w.server.equals(server) || !w.dim.equals(dim) || !OURS.matcher(w.name).matches()) return false;
			Long at = placedAt.get(w);
			if (at != null && now - at < GRACE) return false;
			Vec3 p = w.pos();
			return p != null && p.distanceTo(me) < REACHED;
		});
		if (changed) ConfigManager.saveLater();
	}
}
