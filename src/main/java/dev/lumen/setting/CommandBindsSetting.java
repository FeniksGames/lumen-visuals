package dev.lumen.setting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** Список «клавиша → команда». Редактируется прямо в карточке модуля. */
public class CommandBindsSetting extends Setting<List<CommandBindsSetting.Bind>> {
	public static final int MAX = 32;

	public static final class Bind implements Bindable {
		public String command = "";
		private int key = -1;

		@Override
		public int getKey() {
			return key;
		}

		@Override
		public void setKey(int key) {
			this.key = key;
		}

		@Override
		public String getName() {
			return command.isBlank() ? "команды" : command.trim();
		}
	}

	public CommandBindsSetting(String name) {
		super(name, new ArrayList<>());
	}

	public List<Bind> list() {
		return value;
	}

	public Bind add() {
		Bind b = new Bind();
		if (value.size() < MAX) value.add(b);
		return b;
	}

	public void remove(Bind b) {
		value.remove(b);
	}

	@Override
	public void reset() {
		value.clear();
	}

	@Override
	public JsonElement toJson() {
		JsonArray arr = new JsonArray();
		for (Bind b : value) {
			if (b.command.isBlank() && b.key < 0) continue; // пустые строки не храним
			JsonObject o = new JsonObject();
			o.addProperty("command", b.command);
			o.addProperty("key", b.key);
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
			Bind b = new Bind();
			if (o.has("command")) b.command = o.get("command").getAsString();
			if (o.has("key")) b.key = o.get("key").getAsInt();
			value.add(b);
		}
	}
}
