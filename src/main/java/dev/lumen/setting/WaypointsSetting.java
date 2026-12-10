package dev.lumen.setting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Метки: имя + координаты, привязаны к серверу и измерению. Координаты хранятся
 * текстом — так в поле можно спокойно набрать «-» перед числом.
 */
public class WaypointsSetting extends Setting<List<WaypointsSetting.Waypoint>> {
	public static final int MAX = 64;
	public static final String[] DIMS = {"minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"};

	public static final class Waypoint {
		public String name = "Метка";
		public String x = "0", y = "64", z = "0";
		public boolean visible = true;
		/** Сервер, на котором метку поставили (ip или «sp:мир»). */
		public String server = "";
		public String dim = DIMS[0];
		/** Временная метка (ивент): когда исчезнет, мс. 0 — постоянная. Временные в конфиг не пишутся. */
		public long expires;

		public boolean isTemporary() {
			return expires > 0;
		}

		/** Центр блока или null, если координаты не числа. */
		public Vec3 pos() {
			try {
				return new Vec3(Integer.parseInt(x.trim()) + 0.5, Integer.parseInt(y.trim()), Integer.parseInt(z.trim()) + 0.5);
			} catch (NumberFormatException e) {
				return null;
			}
		}

		public String dimLabel() {
			return switch (dim) {
				case "minecraft:the_nether" -> "Ад";
				case "minecraft:the_end" -> "Энд";
				default -> "Верх";
			};
		}

		public void cycleDim() {
			int i = 0;
			for (int k = 0; k < DIMS.length; k++) if (DIMS[k].equals(dim)) i = k;
			dim = DIMS[(i + 1) % DIMS.length];
		}
	}

	public WaypointsSetting(String name) {
		super(name, new ArrayList<>());
	}

	public List<Waypoint> list() {
		return value;
	}

	public boolean canAdd() {
		return value.size() < MAX;
	}

	public void add(Waypoint w) {
		if (canAdd()) value.add(w);
	}

	public void remove(Waypoint w) {
		value.remove(w);
	}

	@Override
	public void reset() {
		value.clear();
	}

	@Override
	public JsonElement toJson() {
		JsonArray arr = new JsonArray();
		for (Waypoint w : value) {
			if (w.isTemporary()) continue;
			JsonObject o = new JsonObject();
			o.addProperty("name", w.name);
			o.addProperty("x", w.x);
			o.addProperty("y", w.y);
			o.addProperty("z", w.z);
			o.addProperty("visible", w.visible);
			o.addProperty("server", w.server);
			o.addProperty("dim", w.dim);
			arr.add(o);
		}
		return arr;
	}

	@Override
	public void fromJson(JsonElement json) {
		if (!json.isJsonArray()) return;
		value.clear();
		for (JsonElement e : json.getAsJsonArray()) {
			if (!e.isJsonObject() || value.size() >= MAX) continue;
			JsonObject o = e.getAsJsonObject();
			Waypoint w = new Waypoint();
			if (o.has("name")) w.name = o.get("name").getAsString();
			if (o.has("x")) w.x = o.get("x").getAsString();
			if (o.has("y")) w.y = o.get("y").getAsString();
			if (o.has("z")) w.z = o.get("z").getAsString();
			if (o.has("visible")) w.visible = o.get("visible").getAsBoolean();
			if (o.has("server")) w.server = o.get("server").getAsString();
			if (o.has("dim")) w.dim = o.get("dim").getAsString();
			value.add(w);
		}
	}
}
