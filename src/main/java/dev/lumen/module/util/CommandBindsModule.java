package dev.lumen.module.util;

import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.setting.CommandBindsSetting;

/** Клавиша → команда или сообщение в чат (/home, /spawn, /warp event…). */
public class CommandBindsModule extends Module {
	public final CommandBindsSetting binds = add(new CommandBindsSetting("Команды").describe("Впиши команду (с / — команда, без / — сообщение в чат), нажми «Клавиша» и выбери кнопку. ПКМ по клавише — снять бинд."));

	public CommandBindsModule() {
		super("CommandBinds", "Команда по нажатию клавиши, например /home", Category.CLIENT);
		about("Свои клавиши на команды: нажал — и ушла команда, например /home или /warp event. Срабатывает, только когда не открыт чат или меню.");
		setEnabledSilently(true);
	}

	@Override
	public void onKeyPress(int key) {
		if (mc.player == null || mc.getConnection() == null) return;
		for (CommandBindsSetting.Bind b : binds.list()) {
			if (b.getKey() != key) continue;
			String c = b.command.trim();
			if (c.isEmpty()) continue;
			if (c.startsWith("/")) mc.getConnection().sendCommand(c.substring(1));
			else mc.getConnection().sendChat(c);
		}
	}
}
