package dev.lumen.module.util;

import dev.lumen.hud.HudStyle;
import dev.lumen.i18n.Lang;
import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.render.Projection;
import dev.lumen.render.WorldRenderer3D;
import dev.lumen.render.ui.Icons;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.SliderSetting;
import dev.lumen.setting.WaypointsSetting;
import dev.lumen.setting.WaypointsSetting.Waypoint;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Метки по координатам (ивент, база, шахта): плашка с именем и дистанцией видна
 * сквозь стены, за краем экрана — стрелка. Метки помнят сервер и измерение.
 */
public class WaypointsModule extends Module {
	public final BoolSetting beam = add(new BoolSetting("Луч в небо", true).describe("Над меткой светится луч — видно издалека."));
	public final BoolSetting arrows = add(new BoolSetting("Стрелки за краем экрана", true).describe("Если метка сзади или сбоку — у края экрана стрелка, куда повернуться."));
	public final SliderSetting scale = add(new SliderSetting("Размер плашек", 1.0, 0.6, 1.6, 0.05).describe("Размер плашек с названием и дистанцией."));
	public final WaypointsSetting points = add(new WaypointsSetting("Метки").describe("Пиши X Y Z (пробел — к следующему полю) или вставь «X Y Z» из чата через Ctrl+V. «Где стою» — метка на твоём месте. Переключатель скрывает метку, чип справа — измерение."));

	public WaypointsModule() {
		super("Waypoints", "Метки по координатам, видно сквозь стены", Category.CLIENT);
		about("Метки по координатам: вводишь X Y Z — и в мире видно, куда идти, даже сквозь стены. Для каждого сервера свой список.");
		setEnabledSilently(true);
	}

	// ------------------------------------------------------------------ сервер / измерение

	/** Ключ текущего сервера: ip или «sp:имя мира». Пусто — не в игре. */
	public static String serverKey() {
		ServerData sd = mc.getCurrentServer();
		if (sd != null && sd.ip != null) return sd.ip.trim().toLowerCase(Locale.ROOT);
		var sp = mc.getSingleplayerServer();
		if (sp != null) return "sp:" + sp.getWorldData().getLevelName();
		return "";
	}

	public static String serverLabel() {
		String k = serverKey();
		if (k.isEmpty()) return "не в игре";
		return k.startsWith("sp:") ? "мир «" + k.substring(3) + "»" : k;
	}

	public static String dimKey() {
		return mc.level == null ? WaypointsSetting.DIMS[0] : mc.level.dimension().identifier().toString();
	}

	/** Метки этого сервера (их и показывает редактор). */
	public static List<Waypoint> forThisServer(WaypointsSetting ws) {
		String k = serverKey();
		List<Waypoint> out = new ArrayList<>();
		for (Waypoint w : ws.list()) if (w.server.equals(k)) out.add(w);
		return out;
	}

	/** Новая метка для этого сервера; here — сразу в позиции игрока. */
	public Waypoint create(boolean here) {
		Waypoint w = new Waypoint();
		w.server = serverKey();
		w.dim = dimKey();
		w.name = "";
		w.x = w.y = w.z = "";
		if (here && mc.player != null) {
			BlockPos p = mc.player.blockPosition();
			w.name = dev.lumen.i18n.Lang.tr("Метка") + " " + (forThisServer(points).size() + 1);
			w.x = String.valueOf(p.getX());
			w.y = String.valueOf(p.getY());
			w.z = String.valueOf(p.getZ());
		}
		points.add(w);
		return w;
	}

	/** Временная метка: имя и координаты. */
	public record TempMark(String name, int x, int y, int z, String dim) {
	}

	/**
	 * Временные метки этого сервера (ивенты) = ровно этот список. Если ничего не поменялось —
	 * метки не пересоздаются (только продлевается срок), чтобы не дёргать редактор.
	 * Через lifeMs без продления метки пропадут сами.
	 */
	public void setTemporary(List<TempMark> marks, long lifeMs) {
		String k = serverKey();
		long expires = System.currentTimeMillis() + lifeMs;
		List<Waypoint> current = new ArrayList<>();
		for (Waypoint w : points.list()) if (w.isTemporary() && w.server.equals(k)) current.add(w);
		boolean same = current.size() == marks.size();
		for (int i = 0; same && i < marks.size(); i++) {
			Waypoint w = current.get(i);
			TempMark m = marks.get(i);
			same = w.name.equals(m.name()) && w.dim.equals(m.dim()) && w.x.equals(String.valueOf(m.x()))
					&& w.y.equals(String.valueOf(m.y())) && w.z.equals(String.valueOf(m.z()));
		}
		if (same) {
			for (Waypoint w : current) w.expires = expires;
			return;
		}
		points.list().removeAll(current);
		for (TempMark m : marks) {
			if (!points.canAdd()) break;
			Waypoint w = new Waypoint();
			w.server = k;
			w.dim = m.dim();
			w.name = m.name();
			w.x = String.valueOf(m.x());
			w.y = String.valueOf(m.y());
			w.z = String.valueOf(m.z());
			w.expires = expires;
			points.add(w);
		}
	}

	/** Убрать временные метки этого сервера (сменилась анархия — ивенты там другие). */
	public void clearTemporary() {
		String k = serverKey();
		points.list().removeIf(w -> w.isTemporary() && w.server.equals(k));
	}

	@Override
	public void onTick() {
		long now = System.currentTimeMillis();
		points.list().removeIf(w -> w.isTemporary() && now > w.expires);
	}

	/** Имя на экране, уже на языке меню: метки ивентов переводим, имена игрока — как есть. */
	public static String displayName(Waypoint w) {
		if (w.name.isBlank()) return Lang.tr("Метка");
		return w.isTemporary() ? Lang.tr(w.name.trim()) : w.name.trim();
	}

	private List<Waypoint> active() {
		String k = serverKey(), d = dimKey();
		List<Waypoint> out = new ArrayList<>();
		for (Waypoint w : points.list()) {
			if (w.visible && w.server.equals(k) && w.dim.equals(d) && w.pos() != null) out.add(w);
		}
		return out;
	}

	private int colorOf(Waypoint w) {
		return Theme.gradient(points.list().indexOf(w) * 0.17);
	}

	// ------------------------------------------------------------------ луч в мире

	@Override
	public void onWorldRender(WorldRenderer3D r) {
		if (!beam.isOn()) return;
		Vec3 cam = r.camera().position();
		for (Waypoint w : active()) {
			Vec3 p = w.pos();
			double dx = p.x - cam.x, dz = p.z - cam.z;
			double dist = Math.sqrt(dx * dx + dz * dz);
			if (dist < 1.5) continue; // стоим в луче — лента вырождается
			// издалека луч толще, чтобы не превращался в нитку
			double width = 0.12 + dist * 0.004;
			int c = colorOf(w);
			float near = (float) Math.min(1, (dist - 1.5) / 4);
			Vec3[] line = {p, p.add(0, 160, 0)};
			// мягкое свечение вокруг + тонкое яркое ядро (смешивание аддитивное)
			int glow = Math.round(45 * near), core = Math.round(150 * near);
			r.ribbon(line, width * 4, i -> ColorUtil.withAlpha(c, i == 0 ? glow : 0), t -> 1);
			r.ribbon(line, width, i -> ColorUtil.withAlpha(c, i == 0 ? core : 0), t -> 1);
		}
	}

	// ------------------------------------------------------------------ плашки на HUD

	public void renderHud(GuiGraphics g) {
		if (mc.player == null || mc.level == null) return;
		float sw = g.guiWidth(), sh = g.guiHeight();
		Vec3 cam = Projection.camera();
		List<Waypoint> list = active();
		// дальние рисуем первыми — ближние ложатся сверху
		list.sort(Comparator.comparingDouble((Waypoint w) -> w.pos().distanceToSqr(cam)).reversed());
		float k = scale.getFloat();
		for (Waypoint w : list) {
			Vec3 p = w.pos().add(0, 0.5, 0);
			Projection.Point pt = Projection.project(p, sw, sh);
			if (pt == null) return;
			double dist = p.distanceTo(cam);
			int color = colorOf(w);
			if (pt.onScreen(sw, sh)) tag(g, w, pt.x(), pt.y(), dist, color, k);
			else if (arrows.isOn()) arrow(g, w, pt, sw, sh, color, k);
		}
	}

	private static String distance(double d) {
		return d < 1000 ? Math.round(d) + " м" : String.format(Locale.ROOT, "%.1f км", d / 1000);
	}

	private void tag(GuiGraphics g, Waypoint w, float x, float y, double dist, int color, float k) {
		String name = displayName(w), d = distance(dist);
		float nw = SdfFont.BOLD.rawWidth(name, 7), dw = SdfFont.MEDIUM.width(d, 6);
		float cw = nw + dw + 17, ch = 14;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(k, k);
		// точка на самой метке
		Ui.circle(g, 0, 0, 3.6f, 0xA0000000);
		Ui.circle(g, 0, 0, 2.4f, color);
		// плашка над точкой
		float cx = -cw / 2, cy = -ch - 6;
		HudStyle.card(g, cx, cy, cw, ch);
		Ui.rect(g, cx + 4, cy + 3.5f, 1.5f, ch - 7, 0.75f, color);
		Ui.textRaw(g, SdfFont.BOLD, name, cx + 9, cy + 3.5f, 7, Theme.TEXT);
		Ui.text(g, SdfFont.MEDIUM, d, cx + 9 + nw + 4, cy + 4.25f, 6, Theme.TEXT_DIM);
		// хвостик от плашки к точке
		Ui.rect(g, -0.5f, cy + ch, 1, 6 - 3.6f, 0, ColorUtil.withAlpha(color, 0x90));
		g.pose().popMatrix();
	}

	private void arrow(GuiGraphics g, Waypoint w, Projection.Point pt, float sw, float sh, int color, float k) {
		float dx = pt.dirX(), dy = pt.dirY();
		if (!pt.inFront() && Math.abs(dx) < 1e-3f && Math.abs(dy) < 1e-3f) dy = 1; // ровно за спиной — вниз
		float ang = (float) Math.atan2(dy, dx);
		float rx = sw / 2 - 28 * k, ry = sh / 2 - 28 * k;
		float ax = sw / 2 + (float) Math.cos(ang) * rx, ay = sh / 2 + (float) Math.sin(ang) * ry;
		g.pose().pushMatrix();
		g.pose().translate(ax, ay);
		g.pose().scale(k, k);
		Ui.circle(g, 0, 0, 8, 0xB00C0D12);
		g.pose().pushMatrix();
		// значок «location-arrow» смотрит вправо-вверх (−45°)
		g.pose().rotate(ang + (float) Math.PI / 4);
		Ui.icon(g, Icons.LOCATION_ARROW, 0, 0, 8, color);
		g.pose().popMatrix();
		String name = displayName(w);
		Ui.textCenteredRaw(g, SdfFont.MEDIUM, name, 0, 10, 6, Theme.TEXT_2);
		g.pose().popMatrix();
	}
}
