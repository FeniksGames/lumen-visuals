package dev.lumen.module.util;

import dev.lumen.LumenClient;
import dev.lumen.hud.HudElement;
import dev.lumen.hud.HudManager;
import dev.lumen.hud.HudStyle;
import dev.lumen.hud.Notifications;
import dev.lumen.mixin.PlayerTabOverlayAccessor;
import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.module.ModuleManager;
import dev.lumen.render.ui.Icons;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.ModeSetting;
import dev.lumen.setting.SliderSetting;
import dev.lumen.setting.WaypointsSetting;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Ивенты списком для FunTime и Прайма HolyWorld: каждый со своим временем, фазой, дистанцией и
 * временем пути. FT ничего такого не показывает, поэтому модуль изредка спрашивает его сам
 * ({@code /event delay}), прячет ответ из чата и ведёт отсчёт на клиенте; ивенты, призванные
 * игроками, берёт из объявлений. Расписание Прайма — с открытого API HolyWorld.
 */
public class EventTimerModule extends Module {
	/** Не спрашиваем сервер чаще — иначе кик за спам командами. */
	private static final long MIN_GAP = 15_000;
	/** Сколько ждём ответ на свою команду (его прячем). */
	private static final long REPLY_WINDOW = 4_000;
	/** Первая сверка после входа на анархию — дать серверу «прогрузить» игрока. */
	private static final long JOIN_DELAY = 3_000;
	/** Плановый ивент стартовал — через столько спрашиваем, когда следующий. */
	private static final long AFTER_START = 20_000;
	/** Сколько держать «идёт» у планового ивента после старта. */
	private static final long SHOW_STARTED = 60_000;
	/** Ивент с координатами, чей таймер вышел (фаза сменилась), или объявленный без сверки — держим столько. */
	private static final long KEEP_STALE = 5 * 60_000;
	/** Строки списка идут подряд в одном тике; дольше пауза — список кончился. */
	private static final long LIST_GAP = 1_000;
	/** Сервер не ответил (лобби, лаг) — переспросить через столько, а не через «Сверка раз в». */
	private static final long RETRY_SILENT = 60_000;
	/** Метки ивентов живут, пока модуль их продлевает (раз в секунду). */
	private static final long MARK_LIFE = 60_000;
	/** Сайт HolyWorld: как часто спрашивать, через сколько повторить после ошибки, когда данные протухли. */
	private static final long API_EVERY = 60_000;
	private static final long API_RETRY = 120_000;
	private static final long API_STALE = 15 * 60_000;
	/** Табло и таб HolyWorld перечитываем так часто: по ним видно Прайм. */
	private static final long BOARD_EVERY = 2_000;
	private static final String AUTO = "Авто";
	/** Скорость бега, м/с: время пути считаем не медленнее неё. */
	private static final double SPRINT = 5.6;

	/** Команда вместо серверной (тест подменяет на безвредную); null — у каждого сервера своя. */
	static String queryOverride;
	/** Тест: без сети, данные сайта подаются руками. */
	static boolean apiOffline;
	/** Тест: адрес сервера вместо настоящего (в одиночке его нет). */
	static String addressOverride;

	public final ModeSetting serverMode = add(new ModeSetting("Сервер", AUTO, AUTO, EventServer.FUNTIME.label, EventServer.HW_PRIME.label)
			.describe("«Авто» узнаёт FunTime по адресу, а Прайм HolyWorld — по табло. В хабе, на Лайте и Классике HW, как и на других "
					+ "серверах, модуль молчит. Выбери руками, если заходишь через другой адрес."));
	public final BoolSetting autoQuery = add(new BoolSetting("Спрашивать сервер", true)
			.describe("FunTime: сам пишет /event delay при заходе, раз в несколько минут и после старта ивента. Не чаще раза в 15 с — "
					+ "за спам не кикнет. Ответил «неизвестная команда» (лобби) — молчит до смены мира."));
	public final SliderSetting every = add(new SliderSetting("Сверка раз в, мин", 3, 1, 15, 1)
			.describe("Как часто переспрашивать FunTime. Между сверками время тикает само, а призванные ивенты добавляются из объявлений."));
	public final BoolSetting hideReply = add(new BoolSetting("Прятать ответ", true)
			.describe("Ответ на свою команду не засоряет чат. Если пишешь команду сам — ответ видно, но список тоже обновится."));
	public final BoolSetting hwApi = add(new BoolSetting("Сайт HolyWorld", true)
			.describe("Прайм HolyWorld: расписание и идущие ивенты с открытого API api.holyworld.me. О тебе туда ничего не уходит."));
	public final SliderSetting rows = add(new SliderSetting("Строк в списке", 8, 3, 20, 1)
			.describe("Сколько ивентов показывать. Плановые — сверху, дальше ближние к тебе; остальные — строкой «+N ещё»."));
	public final ModeSetting marks = add(new ModeSetting("Метки на ивенты", "Ближайший", "Ближайший", "Все", "Нет")
			.describe("Метка сквозь стены (нужен включённый Waypoints): на ближайший ивент, на все из списка или ни на какой."));
	public final BoolSetting arrow = add(new BoolSetting("Стрелка к ивенту", true)
			.describe("Плашка со стрелкой-компасом к ближайшему ивенту с координатами: куда идти, сколько метров и за сколько дойдёшь. "
					+ "Двигается в редакторе HUD. В списке у таких ивентов тоже стрелки."));
	public final BoolSetting eta = add(new BoolSetting("Время пути", true)
			.describe("Рядом с дистанцией — за сколько дойдёшь: по твоей скорости (бег, элитры, лошадь), но не медленнее бега."));
	public final BoolSetting nearAlert = add(new BoolSetting("Тревога рядом", true)
			.describe("Всплывашка со звуком, когда ивент с координатами появился недалеко от тебя."));
	public final SliderSetting nearRadius = add(new SliderSetting("Радиус тревоги, м", 500, 50, 3000, 50)
			.describe("Насколько близко должен появиться ивент, чтобы поднять тревогу."));
	public final BoolSetting beacons = add(new BoolSetting("Загадочные маяки", false)
			.describe("FunTime: показывать «Загадочный маяк», которые призывают игроки. Их бывает по несколько в минуту, поэтому по умолчанию скрыты."));
	public final BoolSetting remind = add(new BoolSetting("Напоминание", true)
			.describe("Всплывашка со звуком незадолго до планового ивента и в момент старта."));
	public final SliderSetting remindAt = add(new SliderSetting("Напомнить за, сек", 60, 10, 300, 10)
			.describe("За сколько секунд до планового ивента напомнить."));

	/** Ивент из списка, объявления или с сайта. */
	static final class Ev {
		String name;
		String phase = "";
		/** Когда кончится текущая фаза, мс; 0 — время неизвестно. */
		long endsAt;
		/** Координаты {x, y, z}; null — плановый ивент сервера, места ещё нет. */
		int[] pos;
		/** Из объявления, сервер ещё не подтвердил сверкой. */
		final boolean announced;
		/** Когда видели последний раз (объявленный без сверки живёт от этого момента). */
		long seenAt;
		boolean reminded, started;
		/** С сайта HolyWorld: живёт до следующего обновления, сверка чатом его не трогает. */
		boolean fromApi;
		/** Уже проверили на «Тревогу рядом». */
		boolean nearChecked;

		Ev(String name, boolean announced, long now) {
			this.name = name;
			this.announced = announced;
			this.seenAt = now;
		}
	}

	private final List<Ev> events = new ArrayList<>();
	/** Когда последний раз спросили сервер. */
	long lastQuery = -MIN_GAP;
	private long lastMarkSync;
	/** Когда спросить сервер в следующий раз. */
	long nextQueryAt;
	/** До какого момента сообщения сервера считаем ответом на свою команду. */
	long replyUntil;
	/** Ждём ответ на свою команду и ещё ничего не получили. */
	private boolean awaitingReply;
	/** Когда сервер последний раз ответил на свою команду (0 — ни разу). */
	private long lastReplyAt;
	/** Идёт приём списка: строки «|| Статус» относятся к последней записи. */
	private boolean inList, listHidden;
	private long listAt;
	private Ev current;
	/** Ивенты до сверки — чтобы не напоминать второй раз о том же. */
	private List<Ev> previous = List.of();
	private long syncedAt;
	private ClientLevel lastLevel;
	private ResourceKey<Level> lastDim;
	private EventServer lastServer;

	// HolyWorld: Прайм по табло, сайт
	private boolean hwPrimeBoard, boardLogged;
	private ClientLevel boardLevel;
	private long boardAt, apiNextAt, apiOkAt;
	private boolean apiBusy, apiFailing;
	/** Поколение мира: ответ сайта на запрос из прошлого мира выбрасываем. */
	private int gen;
	/** Сервер ответил «неизвестная команда» (лобби) — до смены мира не спрашиваем. */
	boolean cmdMissing;
	/** Ивенты, о которых уже была «Тревога рядом» (та же точка после сверки — не новый ивент). */
	private final List<Ev> nearSeen = new ArrayList<>();
	/** Последняя всплывашка (для теста). */
	String lastAlert = "";
	/** Скорость игрока по горизонтали, м/с (сглаженная) — для времени пути. */
	private double speed;
	private Vec3 lastPos;

	public EventTimerModule() {
		super("EventTimer", "Ивенты FT и HW Прайм: время, фаза, дистанция", Category.CLIENT);
		about("Список ивентов FunTime и Прайма HolyWorld: у каждого время до старта или до конца фазы, дистанция и время пути, "
				+ "стрелка к ближайшему. На FT модуль сам спрашивает /event delay и прячет ответ, ивенты от игроков берёт из объявлений; "
				+ "на Прайме — расписание с сайта HolyWorld. На других серверах молчит.");
		setEnabledSilently(true);
		HudManager.register(new Element(this));
		HudManager.register(new ArrowElement(this));
	}

	// ------------------------------------------------------------------ где работаем

	/** Под какой сервер работаем сейчас; null — не в игре или сервер не наш. */
	public EventServer server() {
		if (mc.getConnection() == null) return null;
		EventServer forced = EventServer.byLabel(serverMode.get());
		if (forced != null) return forced;
		EventServer s = EventServer.byAddress(address());
		if (s == EventServer.HW_PRIME && !hwPrimeBoard) return null; // хаб, Лайт, Классик — не наше
		return s;
	}

	private static String address() {
		return addressOverride != null ? addressOverride : WaypointsModule.serverKey();
	}

	public boolean applies() {
		return server() != null;
	}

	/** Чем спрашивать сервер; null — в чат не спрашиваем. */
	private static String command(EventServer s) {
		if (s.command == null) return null;
		return queryOverride != null ? queryOverride : s.command;
	}

	@Override
	protected void onEnable() {
		lastLevel = null;
		lastServer = null;
		nextQueryAt = 0;
	}

	@Override
	protected void onDisable() {
		events.clear();
		gen++;
		apiBusy = false;
		if (mc.player != null) ModuleManager.get(WaypointsModule.class).clearTemporary();
	}

	// ------------------------------------------------------------------ тик

	@Override
	public void onTick() {
		long now = System.currentTimeMillis();
		trackSpeed();
		// HolyWorld: Прайм видно только по табло — читаем его и пока модуль молчит (хаб → Прайм)
		if (mc.level != boardLevel) {
			boardLevel = mc.level;
			hwPrimeBoard = boardLogged = false;
			boardAt = 0;
		}
		if (EventServer.byLabel(serverMode.get()) == null && EventServer.byAddress(address()) == EventServer.HW_PRIME
				&& now - boardAt >= BOARD_EVERY) {
			boardAt = now;
			scanBoard();
		}
		EventServer srv = server();
		if (srv == null) {
			lastLevel = null; // зайдём на сервер — это будет «новый мир»
			lastServer = null;
			return;
		}

		// Новый мир или другой сервер: зашли, сменили анархию (лобби — другое измерение), прошли
		// портал, табло показало Прайм. Смерть мир не пересоздаёт. Сервер переспрашиваем всегда;
		// список сбрасываем, если это не портал между обычными адом/энд/верхом.
		if (mc.level != lastLevel || srv != lastServer) {
			ResourceKey<Level> dim = mc.level.dimension();
			boolean portal = srv == lastServer && lastLevel != null && !dim.equals(lastDim) && isVanilla(dim) && isVanilla(lastDim);
			boolean newWorld = mc.level != lastLevel;
			lastLevel = mc.level;
			lastDim = dim;
			lastServer = srv;
			if (!portal) {
				events.clear();
				previous = List.of();
				inList = false;
				current = null;
				syncedAt = 0;
				apiOkAt = 0;
				apiBusy = false;
				gen++;
				ModuleManager.get(WaypointsModule.class).clearTemporary();
				if (newWorld) nearSeen.clear();
			}
			nextQueryAt = now + JOIN_DELAY;
			apiNextAt = now + 1_000;
			cmdMissing = false; // в новом мире (анархия после лобби) команда может быть
		}
		if (awaitingReply && now > replyUntil) {
			awaitingReply = false; // сервер промолчал (в лобби /event нет) — скоро ещё раз
			nextQueryAt = Math.min(nextQueryAt, now + RETRY_SILENT);
		}
		if (inList && now - listAt > LIST_GAP) inList = false;

		for (Ev e : events) {
			if (e.endsAt == 0) continue;
			long left = e.endsAt - now;
			boolean planned = e.pos == null;
			if (planned && remind.isOn() && !e.reminded && left > 0 && left <= remindAt.get() * 1000) {
				e.reminded = true;
				alert(e.name + " через " + EventText.format((left + 999) / 1000));
			}
			if (!e.started && left <= 0) {
				e.started = true;
				if (planned) {
					e.reminded = true;
					if (remind.isOn()) alert(e.name + " — начался!");
					// узнать, когда следующий
					if (e.fromApi) apiNextAt = Math.min(apiNextAt, now + AFTER_START);
					else nextQueryAt = Math.min(nextQueryAt, now + AFTER_START);
				}
			}
		}
		events.removeIf(e -> stale(e, now));
		checkNear();
		if (apiOkAt > 0 && now - apiOkAt > API_STALE) {
			events.removeIf(e -> e.fromApi); // сайт давно молчит — его данным больше не верим
			apiOkAt = 0;
		}

		String cmd = command(srv);
		if (autoQuery.isOn() && cmd != null && !cmdMissing) {
			if (nextQueryAt == 0) nextQueryAt = now + JOIN_DELAY;
			if (now >= nextQueryAt && now - lastQuery >= MIN_GAP) query(cmd, now);
		}
		if (srv == EventServer.HW_PRIME && hwApi.isOn() && !apiOffline && !apiBusy && now >= apiNextAt) fetchApi(now);
		if (now - lastMarkSync >= 1000) {
			lastMarkSync = now;
			syncMarks();
		}
	}

	private static boolean isVanilla(ResourceKey<Level> dim) {
		return dim.equals(Level.OVERWORLD) || dim.equals(Level.NETHER) || dim.equals(Level.END);
	}

	private static boolean stale(Ev e, long now) {
		if (e.fromApi) return false; // живёт до следующего ответа сайта
		if (e.endsAt == 0) return e.announced && now - e.seenAt > KEEP_STALE;
		long over = now - e.endsAt;
		if (over <= 0) return false;
		if (e.pos == null) return over > SHOW_STARTED;
		if (e.phase.equals("лутание")) return true; // лутание кончилось — ивента больше нет
		return over > KEEP_STALE; // фаза сменилась — ждём сверку
	}

	private void query(String cmd, long now) {
		var conn = mc.getConnection();
		if (conn == null) return;
		conn.sendCommand(cmd);
		lastQuery = now;
		replyUntil = now + REPLY_WINDOW;
		awaitingReply = true;
		nextQueryAt = now + Math.round(every.get() * 60_000);
	}

	private void alert(String text) {
		lastAlert = text;
		Notifications.push("Ивенты", text, true);
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 1.5f));
	}

	/** Метки сквозь стены на ивенты с координатами: ближайший или все. */
	private void syncMarks() {
		WaypointsModule wm = ModuleManager.get(WaypointsModule.class);
		List<WaypointsModule.TempMark> list = new ArrayList<>();
		if (!marks.is("Нет")) {
			int limit = marks.is("Все") ? 20 : 1;
			for (Ev e : byDistance()) {
				if (list.size() >= limit) break;
				list.add(new WaypointsModule.TempMark(e.name, e.pos[0], e.pos[1], e.pos[2], WaypointsSetting.DIMS[0]));
			}
		}
		wm.setTemporary(list, MARK_LIFE);
	}

	/** Ивенты с координатами, ближние первыми. */
	private List<Ev> byDistance() {
		List<Ev> out = new ArrayList<>();
		for (Ev e : events) if (e.pos != null) out.add(e);
		if (mc.player != null) {
			Vec3 me = mc.player.position();
			out.sort(Comparator.comparingDouble(e -> me.distanceToSqr(e.pos[0] + 0.5, e.pos[1], e.pos[2] + 0.5)));
		}
		return out;
	}

	private static double distanceTo(Vec3 me, int[] pos) {
		return me.distanceTo(new Vec3(pos[0] + 0.5, pos[1], pos[2] + 0.5));
	}

	/** Ивент с координатами появился недалеко — тревога. Раз на ивент: та же точка после сверки — не новый. */
	private void checkNear() {
		if (mc.player == null) return;
		Vec3 me = mc.player.position();
		for (Ev e : events) {
			if (e.pos == null || e.nearChecked) continue;
			e.nearChecked = true;
			boolean known = false;
			for (Ev s : nearSeen) known |= s.name.equals(e.name) && near(s.pos, e.pos);
			if (known) continue;
			nearSeen.add(e);
			if (nearSeen.size() > 100) nearSeen.remove(0);
			double d = distanceTo(me, e.pos);
			if (nearAlert.isOn() && d <= nearRadius.get()) {
				alert(e.name + " рядом · " + distance(d) + (eta.isOn() ? " · дойдёшь за " + EventText.format(etaSeconds(d)) : ""));
			}
		}
	}

	/** Скорость по горизонтали, сглаженная за ~секунду; телепорт и смена мира не в счёт. */
	private void trackSpeed() {
		if (mc.player == null) {
			lastPos = null;
			return;
		}
		Vec3 p = mc.player.position();
		if (lastPos != null) {
			double v = Math.hypot(p.x - lastPos.x, p.z - lastPos.z) * 20;
			if (v < 120) speed += (v - speed) * 0.05;
		}
		lastPos = p;
	}

	/** Секунд пути до точки: по твоей скорости, но не медленнее бега. */
	long etaSeconds(double dist) {
		return Math.round(dist / Math.max(speed, SPRINT));
	}

	/** Куда повернуть стрелку к точке, рад: 0 — прямо, плюс — вправо. */
	static float bearing(Vec3 me, float yaw, int[] pos) {
		double dx = pos[0] + 0.5 - me.x, dz = pos[2] + 0.5 - me.z;
		double target = Math.toDegrees(Math.atan2(-dx, dz)); // как yaw в Minecraft: 0 — юг, 90 — запад
		return (float) Math.toRadians(Mth.wrapDegrees(target - yaw));
	}

	/** Ближайший ивент с координатами для стрелки: «имя|дистанция|время пути» или пусто. */
	String arrowText() {
		List<Ev> near = byDistance();
		if (near.isEmpty() || mc.player == null) return "";
		Ev e = near.get(0);
		double d = distanceTo(mc.player.position(), e.pos);
		return e.name + "|" + distance(d) + "|" + EventText.format(etaSeconds(d));
	}

	// ------------------------------------------------------------------ HolyWorld: табло и сайт

	/** Табло и таб: «прайм» в них — мы на Прайме (на Лайте там «сололайт», на Классике «классик»). */
	private void scanBoard() {
		String text = boardText();
		if (text.isEmpty()) return;
		boolean prime = text.contains("прайм") || text.contains("prime");
		if (prime != hwPrimeBoard || !boardLogged) {
			boardLogged = true;
			log(prime ? "HolyWorld: по табло это Прайм — показываю ивенты" : "HolyWorld: по табло не Прайм (хаб, Лайт, Классик) — молчу");
		}
		hwPrimeBoard = prime;
	}

	private String boardText() {
		return EventText.normalize(sidebarText() + "\n" + tabText());
	}

	/** Табло справа: заголовок и строки, как их видит игрок. */
	private String sidebarText() {
		StringBuilder b = new StringBuilder();
		if (mc.level != null) {
			Scoreboard sb = mc.level.getScoreboard();
			Objective obj = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
			if (obj != null) {
				b.append(obj.getDisplayName().getString()).append('\n');
				for (PlayerScoreEntry s : sb.listPlayerScores(obj)) {
					if (s.isHidden()) continue;
					b.append(PlayerTeam.formatNameForTeam(sb.getPlayersTeam(s.owner()), s.ownerName()).getString()).append('\n');
				}
			}
		}
		return b.toString();
	}

	private String tabText() {
		PlayerTabOverlayAccessor tab = (PlayerTabOverlayAccessor) mc.gui.getTabList();
		StringBuilder b = new StringBuilder();
		if (tab.lumen$header() != null) b.append(tab.lumen$header().getString()).append('\n');
		if (tab.lumen$footer() != null) b.append(tab.lumen$footer().getString());
		return b.toString();
	}

	/** Запрос к сайту; результат применяется в потоке клиента, если мир за это время не сменился. */
	private void fetchApi(long now) {
		int g = gen;
		apiBusy = true;
		apiNextAt = now + API_EVERY;
		HolyWorldApi.get("/v2/prime/events/timetable").thenCombine(HolyWorldApi.get("/v2/prime/events/current"), (tt, cur) -> {
			List<HolyWorldApi.Planned> plan = HolyWorldApi.timetable(tt);
			List<String> running = HolyWorldApi.running(cur);
			return (Runnable) () -> applyPrime(plan, running, System.currentTimeMillis());
		}).whenComplete((apply, err) -> mc.execute(() -> {
			if (g != gen) return; // другой мир или модуль выключали — ответ устарел
			apiBusy = false;
			if (err != null) {
				apiNextAt = System.currentTimeMillis() + API_RETRY;
				if (!apiFailing) log("api.holyworld.me не ответил: " + (err.getCause() != null ? err.getCause() : err));
				apiFailing = true;
				return;
			}
			apiFailing = false;
			if (isEnabled()) apply.run();
		}));
	}

	/** Расписание Прайма: идущие — «идёт», остальные — отсчёт до старта. */
	void applyPrime(List<HolyWorldApi.Planned> plan, List<String> running, long now) {
		List<Ev> old = new ArrayList<>();
		for (Ev e : events) if (e.fromApi) old.add(e);
		events.removeIf(e -> e.fromApi);
		for (String n : running) events.add(apiEvent(n, now)); // «идёт» и так справа
		for (HolyWorldApi.Planned p : plan) {
			if (running.contains(p.name())) continue; // идёт сейчас — следующий запуск покажем после конца
			Ev e = new Ev(p.name(), false, now);
			e.fromApi = true;
			e.endsAt = p.at();
			if (p.at() <= now) e.started = e.reminded = true; // сайт отстал: уже должен идти — без всплывашки
			for (Ev o : old) {
				if (o.name.equals(e.name) && Math.abs(o.endsAt - e.endsAt) < 30_000) {
					e.reminded |= o.reminded;
					e.started |= o.started;
				}
			}
			events.add(e);
		}
		syncedAt = now;
		apiOkAt = now;
	}

	private static Ev apiEvent(String name, long now) {
		Ev e = new Ev(name, false, now);
		e.fromApi = true;
		e.endsAt = now - 1; // уже идёт
		e.started = e.reminded = true;
		return e;
	}

	// ------------------------------------------------------------------ сообщения сервера

	/**
	 * Системное сообщение сервера (не чат игрока). false — спрятать из чата.
	 * Вызывается из потока клиента.
	 */
	public boolean onGameMessage(Component message, boolean overlay) {
		if (!isEnabled() || overlay) return true;
		EventServer srv = server();
		if (srv == null) return true;
		long now = System.currentTimeMillis();
		boolean asked = now <= replyUntil;
		String text = message.getString();

		// рамка «╔══« Аирдроп »══╗ … на координатах [x y z]» — ивент призвали; не прячем
		String box = EventText.boxTitle(text);
		if (box != null) {
			inList = false;
			announce(box, text, now);
			return true;
		}

		boolean hide = false, ours = false;
		for (String line : EventText.parts(text)) {
			String low = EventText.normalize(line);
			if (EventText.isListHeader(low)) {
				startList(asked, now);
				hide |= listHidden;
				ours = true;
				continue;
			}
			EventText.Entry entry = EventText.listEntry(line);
			// без заголовка список принимаем, только если ждём ответ или запись явно про ивент:
			// у сервера бывают и другие нумерованные списки (правила, аукцион)
			if (entry != null && (inList || asked || EventText.isEventLine(low))) {
				if (!inList) startList(asked, now); // список без заголовка
				addEntry(entry, now);
				hide |= listHidden;
				ours = true;
				continue;
			}
			EventText.Field field = inList && current != null ? EventText.listField(line) : null;
			if (field != null) {
				applyField(current, field, now);
				listAt = now;
				hide |= listHidden;
				ours = true;
				continue;
			}
			inList = false;
			if ((low.contains("ивент") || low.contains("event")) && !EventText.looksLikePlayerChat(low)) {
				// одной строкой: «До следующего ивента: 1393 секунд» (старый формат FT)
				long sec = EventText.seconds(low);
				if (sec >= 0 && EventText.coords(low) == null) {
					if (asked) startList(true, now);
					else events.removeIf(x -> x.pos == null && !x.fromApi && x.name.equals("Следующий ивент"));
					Ev e = new Ev("Следующий ивент", false, now);
					e.endsAt = now + sec * 1000;
					inherit(e);
					events.add(e);
					inList = false;
					hide |= asked;
					ours = true;
					continue;
				}
			}
			if (asked && EventText.isQueryNoise(low)) {
				hide = true; // «неизвестная команда» и т.п. — тоже ответ нам
				ours = true;
			}
		}
		// «Неизвестная или неполная команда… event delay<--[ЗДЕСЬ]»: тут команды нет (лобби) — не спамим до смены мира.
		// Бывает одним сообщением, а ванилла шлёт двумя (текст и отдельно «event delay<--[ЗДЕСЬ]»).
		// Ошибка про другую команду (свою опечатку игрок мог отправить в те же 4 с) не в счёт.
		String cmd = command(srv);
		if (asked && cmd != null) {
			String low = EventText.normalize(text);
			boolean pointer = low.contains("<--");
			if (EventText.isUnknownCommand(low) && (!pointer || low.contains(cmd)) || pointer && low.contains(cmd + "<--")) {
				hide = ours = true;
				if (!cmdMissing) log("сервер не знает /" + cmd + " — до смены мира не спрашиваю");
				cmdMissing = true;
			}
		}
		if (asked && ours) {
			awaitingReply = false;
			lastReplyAt = now;
		}
		// в лог — ответ про ивенты: по нему видно, если сервер поменял формат
		if (asked && ours && !EventText.looksLikePlayerChat(EventText.normalize(text))) {
			log("ответ сервера: " + text.replace('\n', ' '));
		}
		return !(hide && hideReply.isOn());
	}

	/**
	 * Начало свежего списка: он заменяет всё, что было из чата. Объявленные остаются, пока сервер
	 * не подтвердит ту же точку (загадочных маяков в /event delay нет вовсе); данные сайта — свои.
	 */
	private void startList(boolean asked, long now) {
		previous = new ArrayList<>(events);
		events.removeIf(e -> !e.announced && !e.fromApi);
		inList = true;
		listHidden = asked;
		listAt = now;
		current = null;
		syncedAt = now;
	}

	/** Ивент из чата; такой же с сайта (без координат) убираем. */
	private Ev addChatEvent(String name, long now) {
		Ev e = new Ev(name, false, now);
		events.removeIf(x -> x.fromApi && x.name.equals(name));
		events.add(e);
		return e;
	}

	private void addEntry(EventText.Entry entry, long now) {
		listAt = now;
		Ev e;
		if (entry.isNextUnknown()) {
			e = addChatEvent("Следующий ивент", now);
			long sec = EventText.seconds(EventText.normalize(entry.rest()));
			if (sec >= 0) e.endsAt = now + sec * 1000;
		} else {
			e = addChatEvent(EventText.displayName(entry.name()), now);
			// «[1] Вулкан: Начнётся через 32 сек» — статус бывает в той же строке
			if (!entry.rest().isBlank()) applyStatus(e, entry.rest(), now);
		}
		inherit(e);
		current = e;
	}

	private void applyField(Ev e, EventText.Field f, long now) {
		if (f.key().startsWith("статус") || f.key().startsWith("status")) {
			applyStatus(e, f.value(), now);
		} else if (f.key().startsWith("координат") || f.key().startsWith("coord")) {
			int[] xyz = EventText.coords(EventText.normalize(f.value()));
			if (xyz != null) {
				e.pos = xyz;
				events.removeIf(x -> x.announced && near(x.pos, xyz)); // объявленный подтвердился сверкой
			}
		}
		inherit(e);
	}

	private static void applyStatus(Ev e, String status, long now) {
		long sec = EventText.seconds(EventText.normalize(status));
		e.endsAt = sec >= 0 ? now + sec * 1000 : 0;
		e.phase = EventText.phase(status, e.name);
	}

	/** Плановый ивент был и до сверки — уже напомненное не повторяем. */
	private void inherit(Ev e) {
		if (e.pos != null || e.endsAt == 0) return;
		for (Ev p : previous) {
			if (p.pos == null && p.name.equals(e.name) && Math.abs(p.endsAt - e.endsAt) < 30_000) {
				e.reminded = p.reminded;
				e.started = p.started;
			}
		}
	}

	private void announce(String title, String text, long now) {
		String name = EventText.displayName(title);
		if (name.equals("Загадочный маяк") && !beacons.isOn()) return;
		int[] xyz = EventText.coords(EventText.normalize(text));
		if (xyz == null) return;
		for (Ev e : events) if (near(e.pos, xyz)) return; // уже знаем этот ивент — рядом та же точка
		Ev e = new Ev(name, true, now);
		e.pos = xyz;
		String low = EventText.normalize(text);
		boolean spawned = low.contains("появил");
		e.phase = low.contains("призван") ? "призван" : spawned ? "появился" : "объявлен";
		String loot = EventText.lootLevel(text);
		if (loot != null) e.phase += " · " + loot;
		// тот же ивент с сайта или «появится через минуту» без координат — теперь есть точка
		events.removeIf(x -> x.pos == null && x.name.equals(name));
		events.add(e);
		log("объявлен ивент: " + name + " " + xyz[0] + " " + xyz[1] + " " + xyz[2]);
		// плановый ивент сервера появился — «до следующего» устарело, спросим новый список
		if (spawned) nextQueryAt = Math.min(nextQueryAt, now + AFTER_START);
	}

	/** Та же точка: сервер в объявлении и в списке пишет координаты с разбросом в пару блоков. */
	private static boolean near(int[] a, int[] b) {
		return a != null && b != null && Math.abs(a[0] - b[0]) <= 8 && Math.abs(a[2] - b[2]) <= 8;
	}

	// ------------------------------------------------------------------ для HUD и теста

	/** «Имя|фаза|секунд осталось или -|x,y,z» по порядку списка. */
	public List<String> describeEvents() {
		long now = System.currentTimeMillis();
		List<String> out = new ArrayList<>();
		for (Ev e : events) {
			String left = e.endsAt == 0 ? "-" : String.valueOf(Math.max(0, (e.endsAt - now + 999) / 1000));
			String pos = e.pos == null ? "" : e.pos[0] + "," + e.pos[1] + "," + e.pos[2];
			out.add(e.name + "|" + e.phase + "|" + left + "|" + pos);
		}
		return out;
	}

	/** Что писать на плашке, когда список пуст: видно, что модуль делает. */
	String emptyStatus(long now) {
		EventServer srv = server();
		if (srv == EventServer.HW_PRIME) {
			if (!hwApi.isOn()) return "Включи «Сайт HolyWorld»";
			if (apiFailing) return "Сайт HolyWorld не отвечает";
			return apiOkAt == 0 ? "Загружаю расписание…" : "В расписании пусто";
		}
		if (srv == null || srv.command == null) return "Ивентов нет";
		if (cmdMissing) return "Тут нет /" + srv.command + " · жду смену мира";
		if (!autoQuery.isOn()) return "Напиши /" + srv.command;
		if (awaitingReply) return "Спрашиваю сервер…";
		String next = EventText.format(Math.max(0, (nextQueryAt - now + 999) / 1000));
		if (lastQuery > 0 && lastReplyAt < lastQuery) return "Сервер молчит · ещё раз через " + next;
		if (lastReplyAt > 0) return "Ивентов сейчас нет";
		return "Спрошу сервер через " + next;
	}

	/** Порядок на экране: плановые по времени (идущие — первыми), затем ближние к игроку. */
	private List<Ev> displayOrder() {
		List<Ev> out = new ArrayList<>();
		for (Ev e : events) if (e.pos == null) out.add(e);
		out.sort(Comparator.comparingLong(e -> e.endsAt == 0 ? Long.MAX_VALUE : e.endsAt));
		out.addAll(byDistance());
		return out;
	}

	private static String distance(double d) {
		return d < 1000 ? Math.round(d) + " м" : String.format(Locale.ROOT, "%.1f км", d / 1000);
	}

	static void log(String text) {
		LumenClient.LOGGER.info("[EventTimer] {}", text);
	}

	private static final class Element extends HudElement {
		private static final float HEADER = 15;
		private static final float ROW = 13;
		private final EventTimerModule m;

		Element(EventTimerModule m) {
			// слева, под инфо и эффектами: справа на FunTime стоит скорборд сервера
			super("events", m, Element::defaultPosition);
			this.m = m;
		}

		/** Под самым нижним элементом левой верхней колонки (ватермарка, инфо, эффекты). */
		private static float[] defaultPosition(int sw, int sh) {
			float bottom = 4;
			for (HudElement e : HudManager.all()) {
				if (e.getId().equals("events") || !e.isActive() || !e.hasPosition()) continue;
				if (e.getX() < sw / 3f && e.getY() < sh / 2f) bottom = Math.max(bottom, e.getY() + e.getHeight() + 4);
			}
			return new float[]{4, bottom};
		}

		/** Строка: значок (angle не NaN — стрелка к ивенту), название, пояснение (фаза · дистанция · путь), время справа. */
		private record Row(int icon, float angle, String name, String detail, String value, int color) {
		}

		@Override
		public void render(GuiGraphics g, DeltaTracker delta, boolean editor) {
			EventServer srv = m.server();
			if (srv == null && !editor) {
				setSize(120, Math.round(HEADER + 6));
				return;
			}
			long now = System.currentTimeMillis();
			int dim = ColorUtil.lerp(Theme.TEXT_DIM, Theme.TEXT_2, 0.5f);
			Vec3 me = mc.player != null ? mc.player.position() : null;
			float yaw = mc.player != null ? mc.player.getViewYRot(delta.getGameTimeDeltaPartialTick(true)) : 0;
			List<Ev> order = m.displayOrder();
			int limit = m.rows.getInt();
			List<Row> rows = new ArrayList<>();
			for (Ev e : order) {
				if (rows.size() >= limit) break;
				String value;
				int color = dim;
				if (e.endsAt == 0) {
					value = "—";
				} else if (e.endsAt > now) {
					long left = e.endsAt - now;
					value = EventText.format((left + 999) / 1000);
					if (e.pos == null && left <= m.remindAt.get() * 1000) {
						color = (now / 500) % 2 == 0 ? Theme.first() : Theme.TEXT;
					}
				} else {
					value = "идёт";
					color = Theme.first();
				}
				String detail = e.phase;
				float angle = Float.NaN;
				if (e.pos != null && me != null) {
					double dist = distanceTo(me, e.pos);
					String d = distance(dist) + (m.eta.isOn() ? " · ~" + EventText.format(m.etaSeconds(dist)) : "");
					detail = detail.isEmpty() ? d : detail + " · " + d;
					if (m.arrow.isOn()) angle = bearing(me, yaw, e.pos);
				}
				int icon = e.pos == null ? Icons.CLOCK : Icons.MAP_MARKER;
				rows.add(new Row(icon, angle, e.name, detail, value, color));
			}
			int more = order.size() - rows.size();
			String empty = null;
			if (rows.isEmpty()) {
				if (editor && srv == null) {
					rows.add(new Row(Icons.CLOCK, Float.NaN, "Метеоритный дождь", "до спавна", "2:42", dim));
					rows.add(new Row(Icons.MAP_MARKER, 0.4f, "Аир-дроп", "лутание · 340 м · ~1:01", "0:27", dim));
					rows.add(new Row(Icons.MAP_MARKER, -2.2f, "Алтарь нежити", "призыв нежити · 1.2 км · ~3:34", "7:47", dim));
				} else {
					empty = m.emptyStatus(now);
				}
			}

			float size = HudStyle.TEXT, small = 6f;
			float nameW = 0, detW = 0, valW = 0;
			for (Row r : rows) {
				nameW = Math.max(nameW, SdfFont.MEDIUM.width(r.name(), size));
				detW = Math.max(detW, SdfFont.MEDIUM.width(r.detail(), small));
				valW = Math.max(valW, SdfFont.MEDIUM.width(r.value(), size));
			}
			if (empty != null) nameW = SdfFont.MEDIUM.width(empty, size);
			String tag = srv != null ? srv.tag : "";
			String status = m.syncedAt > 0 ? ago(now - m.syncedAt) : "";
			float titleW = SdfFont.BOLD.width("Ивенты", size);
			float tagW = tag.isEmpty() ? 0 : SdfFont.MEDIUM.width(tag, small) + 5;
			float statusW = status.isEmpty() ? 0 : SdfFont.MEDIUM.width(status, small) + 10;
			float w = Math.max(120, 7 + 12 + nameW + (detW > 0 ? 8 + detW : 0) + 10 + valW + 7);
			w = Math.max(w, 18 + titleW + tagW + statusW + 7);
			int lines = Math.max(1, rows.size()) + (more > 0 ? 1 : 0);
			float h = HEADER + lines * ROW + 5;
			HudStyle.card(g, 0, 0, w, h);
			Ui.icon(g, Icons.FLAG, 11, 8, 6.5f, Theme.first());
			Ui.text(g, SdfFont.BOLD, "Ивенты", 18, 4.5f, size, Theme.TEXT);
			if (!tag.isEmpty()) Ui.text(g, SdfFont.MEDIUM, tag, 18 + titleW + 5, 5, small, Theme.TEXT_DIM);
			if (!status.isEmpty()) Ui.textRight(g, SdfFont.MEDIUM, status, w - 7, 5, small, Theme.TEXT_DIM);
			Ui.rect(g, 7, HEADER - 1, w - 14, 1, 0, 0x10FFFFFF);
			float y = HEADER + 2;
			if (empty != null) Ui.text(g, SdfFont.MEDIUM, empty, 7, y + 1, size, Theme.TEXT_DIM);
			float detX = 19 + nameW + 8;
			for (Row r : rows) {
				int ic = ColorUtil.lerp(Theme.TEXT_DIM, Theme.first(), 0.6f);
				if (Float.isNaN(r.angle())) Ui.icon(g, r.icon(), 11, y + 5.5f, 6, ic);
				else arrowIcon(g, 11, y + 5.5f, r.angle(), 6, Theme.first());
				Ui.text(g, SdfFont.MEDIUM, r.name(), 19, y + 1, size, Theme.TEXT);
				if (!r.detail().isEmpty()) Ui.text(g, SdfFont.MEDIUM, r.detail(), detX, y + 1.75f, small, Theme.TEXT_DIM);
				Ui.textRight(g, SdfFont.MEDIUM, r.value(), w - 7, y + 1, size, r.color());
				y += ROW;
			}
			if (more > 0) Ui.text(g, SdfFont.MEDIUM, "+" + more + " ещё", 19, y + 1.75f, small, Theme.TEXT_DIM);
			setSize(Math.round(w), Math.round(h));
		}

		/** «сверено 2 мин» — коротко. */
		private static String ago(long ms) {
			long s = ms / 1000;
			return s < 60 ? "сверено" : "сверено " + s / 60 + " мин";
		}
	}

	/** Стрелка «куда идти»: angle 0 — вверх (прямо), плюс — по часовой (вправо). */
	private static void arrowIcon(GuiGraphics g, float x, float y, float angle, float size, int color) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		// значок «location-arrow» смотрит вправо-вверх (−45°)
		g.pose().rotate(angle - (float) Math.PI / 4);
		Ui.icon(g, Icons.LOCATION_ARROW, 0, 0, size, color);
		g.pose().popMatrix();
	}

	/** Плашка-компас к ближайшему ивенту с координатами: стрелка, имя, дистанция и время пути. */
	private static final class ArrowElement extends HudElement {
		private static final float H = 26;
		private static float lastW = 110;
		private final EventTimerModule m;

		ArrowElement(EventTimerModule m) {
			// сверху по центру — как компас; мешает (боссбар) — перетащи
			super("event_arrow", m, (sw, sh) -> new float[]{sw / 2f - lastW / 2f, 4});
			this.m = m;
		}

		@Override
		public boolean isActive() {
			return super.isActive() && m.arrow.isOn();
		}

		@Override
		public void render(GuiGraphics g, DeltaTracker delta, boolean editor) {
			String name, detail;
			float angle;
			Ev near = null;
			if (m.server() != null && mc.player != null) {
				List<Ev> list = m.byDistance();
				if (!list.isEmpty()) near = list.get(0);
			}
			if (near != null) {
				Vec3 me = mc.player.position();
				double dist = distanceTo(me, near.pos);
				name = near.name;
				detail = distance(dist) + (m.eta.isOn() ? " · дойдёшь за " + EventText.format(m.etaSeconds(dist)) : "");
				angle = bearing(me, mc.player.getViewYRot(delta.getGameTimeDeltaPartialTick(true)), near.pos);
			} else if (editor) {
				name = "Аир-дроп";
				detail = "340 м" + (m.eta.isOn() ? " · дойдёшь за 1:01" : "");
				angle = 0.4f;
			} else {
				setSize(Math.round(lastW), Math.round(H));
				return;
			}
			float nameW = SdfFont.BOLD.width(name, HudStyle.TEXT), detW = SdfFont.MEDIUM.width(detail, 6f);
			float w = 27 + Math.max(nameW, detW) + 8;
			HudStyle.card(g, 0, 0, w, H);
			Ui.circle(g, 13, H / 2, 8.5f, ColorUtil.withAlpha(Theme.first(), 0x30));
			arrowIcon(g, 13, H / 2, angle, 8, Theme.first());
			Ui.text(g, SdfFont.BOLD, name, 27, 4.5f, HudStyle.TEXT, Theme.TEXT);
			Ui.text(g, SdfFont.MEDIUM, detail, 27, 14.5f, 6f, Theme.TEXT_DIM);
			lastW = w;
			setSize(Math.round(w), Math.round(H));
		}
	}
}
