/*
 * SosAlerts.java: os avisos do Pedido de Socorro (Fase 6, evento 1): chifre, fogos e o sussurro no chat.
 *
 * DECISÕES DO USUÁRIO (2026-12-09, PROXIMOS_PASSOS.md, evento 1, item 9):
 *  - ponto fixo (sem trajeto): os avisos saem do lugar do pedido (do JNPC, quando ele está no mundo);
 *  - ritmo: rajadas de events.sos_alert_burst avisos (3), com events.sos_alert_interval_seconds (2 s)
 *    entre eles, e events.sos_alert_pause_seconds (15 s) de pausa entre as rajadas;
 *  - CHIFRE (não se gasta): o som do instrumento do chifre do JNPC, com o alcance dele (o chifre de bode
 *    do jogo: 256 blocos, Instruments.GOAT_HORN_RANGE_BLOCKS, conferido nos fontes da 26.1.2);
 *  - FOGOS (se gastam): um foguete do JNPC sobe do lugar. Conferido nos fontes: o foguete só é enviado
 *    aos clientes a até 64 blocos (clientTrackingRange(4) do EntityType.FIREWORK_ROCKET); por isso, para
 *    quem está mais longe (até 256 blocos), o mod toca o som de explosão distante do próprio jogo
 *    (FIREWORK_ROCKET_LARGE_BLAST_FAR), com o mesmo volume que o cliente usa (20);
 *  - com chifre e fogos, eles se alternam; sem nenhum dos dois, só o sussurro guia o jogador;
 *  - SUSSURRO: só para o jogador escolhido (ou quem encontrou), "Você escuta sons de alguém lutando pela
 *    própria vida a noroeste de onde você está...", quando o pedido nasce e a cada
 *    events.sos_whisper_seconds (60 s), com a direção atualizada, enquanto ele ainda não chegou. Textos no
 *    datapack jnpc_messages (motivos sos_whisper e sos_directions).
 *
 * O ESTADO DO RITMO (próximo aviso, avisos que faltam na rajada, próximo sussurro) fica só na memória: um
 * reinício só recomeça o ritmo.
 *
 * CONEXÕES: chamado pelo SosEvents.tick (1 vez por segundo). O chifre e o foguete em si ficam no EventSignals
 * (separado no evento 9, que usa os mesmos sinais). Gasta foguetes do inventário do JNPC quando
 * ele está no mundo; com ele em dados, conta no kit do pedido (SosEvent.Kit) e o SosEvents tira os
 * foguetes do inventário quando ele aparece.
 */
package dev.imstillhere.event;

import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.EventSavedData;
import dev.imstillhere.jnpc.JnpcMessages;
import dev.imstillhere.jnpc.JnpcPlayer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Instrument;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Os avisos do Pedido de Socorro. Só métodos estáticos.
 */
public final class SosAlerts {

	/** Altura (blocos) acima dos pés de onde sai o som e o foguete. */
	private static final double ALERT_HEIGHT = 1.5;

	/**
	 * O ritmo de um pedido, só na memória.
	 *
	 * @param nextAlert   tick do servidor do próximo aviso
	 * @param burstLeft   avisos que faltam na rajada
	 * @param nextWhisper tick do servidor do próximo sussurro
	 * @param lastHorn    {@code true} se o último aviso foi o chifre (para alternar com os fogos)
	 */
	private record Rhythm(long nextAlert, int burstLeft, long nextWhisper, boolean lastHorn) {
	}

	/** O ritmo de cada pedido, por UUID do jogador do JNPC. */
	private static final Map<UUID, Rhythm> RHYTHMS = new HashMap<>();

	/** Só métodos estáticos. */
	private SosAlerts() {
	}

	/**
	 * Avisos de um pedido neste segundo (rajada e sussurro). Chamado pelo SosEvents.tick.
	 *
	 * @param server o servidor
	 * @param event  o pedido (WAITING ou ACTIVE)
	 */
	static void tick(MinecraftServer server, SosEvent event) {
		ServerLevel level = server.getLevel(event.spot.dimension());
		if (level == null) {
			return;
		}
		JnpcPlayer jnpc = server.getPlayerList().getPlayer(event.jnpc) instanceof JnpcPlayer live ? live : null;
		// De onde saem os avisos: o JNPC, se está no mundo; senão o ponto do pedido.
		Vec3 source = jnpc != null ? jnpc.position() : Vec3.atBottomCenterOf(event.spot.pos());
		long now = server.getTickCount();
		Rhythm rhythm = RHYTHMS.computeIfAbsent(event.jnpc, unused -> new Rhythm(now, ImStillHereConfig.EVENTS_SOS_ALERT_BURST.get(), now, false));

		// Sussurro: só antes de o jogador chegar (WAITING).
		long nextWhisper = rhythm.nextWhisper();
		if (event.phase == SosEvent.Phase.WAITING && now >= nextWhisper) {
			whisper(server, event, source);
			nextWhisper = now + ImStillHereConfig.ticks(ImStillHereConfig.EVENTS_SOS_WHISPER_SECONDS);
		}

		long nextAlert = rhythm.nextAlert();
		int burstLeft = rhythm.burstLeft();
		boolean lastHorn = rhythm.lastHorn();
		if (now >= nextAlert) {
			Boolean usedHorn = alert(server, level, event, jnpc, source, lastHorn);
			if (usedHorn != null) {
				lastHorn = usedHorn;
			}
			burstLeft--;
			if (burstLeft > 0) {
				nextAlert = now + ImStillHereConfig.ticks(ImStillHereConfig.EVENTS_SOS_ALERT_INTERVAL_SECONDS);
			} else {
				burstLeft = ImStillHereConfig.EVENTS_SOS_ALERT_BURST.get();
				nextAlert = now + ImStillHereConfig.ticks(ImStillHereConfig.EVENTS_SOS_ALERT_PAUSE_SECONDS);
			}
		}
		RHYTHMS.put(event.jnpc, new Rhythm(nextAlert, burstLeft, nextWhisper, lastHorn));
	}

	/**
	 * Esquece o ritmo dos pedidos que acabaram. Chamado pelo SosEvents.tick depois de conferir todos.
	 *
	 * @param data os dados dos eventos
	 */
	static void forgetEnded(EventSavedData data) {
		RHYTHMS.keySet().removeIf(jnpc -> data.sosOf(jnpc).isEmpty());
	}

	/**
	 * Um aviso: chifre ou foguete (alternando quando há os dois).
	 *
	 * @param server   o servidor
	 * @param level    a dimensão
	 * @param event    o pedido
	 * @param jnpc     o JNPC, se está no mundo
	 * @param source   de onde sai o aviso
	 * @param lastHorn {@code true} se o último aviso foi o chifre
	 * @return {@code true} = tocou o chifre, {@code false} = soltou um foguete, {@code null} = nenhum dos dois
	 */
	private static @Nullable Boolean alert(MinecraftServer server, ServerLevel level, SosEvent event, @Nullable JnpcPlayer jnpc, Vec3 source,
			boolean lastHorn) {
		Holder<Instrument> horn = jnpc != null ? EventSignals.hornOf(jnpc) : event.kit.horn().orElse(null);
		boolean hasRocket = jnpc != null ? EventSignals.rocketSlot(jnpc) >= 0 : event.kit.rocketsLeft() > 0;
		if (horn != null && (!hasRocket || !lastHorn)) {
			EventSignals.playHorn(level, jnpc, source.add(0.0, ALERT_HEIGHT, 0.0), horn.value());
			return true;
		}
		if (hasRocket) {
			launchRocket(server, level, event, jnpc, source);
			return false;
		}
		return null;
	}

	/**
	 * Solta um foguete do JNPC (EventSignals.fireRocket: o de verdade sobe do lugar, visto a até 64 blocos,
	 * e quem está mais longe ouve a explosão distante). O foguete é gasto: do inventário, com o JNPC no
	 * mundo; senão, contado no kit do pedido.
	 *
	 * @param server o servidor
	 * @param level  a dimensão
	 * @param event  o pedido
	 * @param jnpc   o JNPC, se está no mundo
	 * @param source de onde sai o foguete
	 */
	private static void launchRocket(MinecraftServer server, ServerLevel level, SosEvent event, @Nullable JnpcPlayer jnpc, Vec3 source) {
		ItemStack rocket;
		if (jnpc != null) {
			rocket = EventSignals.takeRocket(jnpc, "distress call alert");
			if (rocket == null) {
				return; // não deveria acontecer: alert() só chama com foguete no inventário
			}
		} else {
			rocket = event.kit.rocket().copyWithCount(1);
			event.kit = event.kit.withOneUsed();
			EventSavedData.get(server).setDirty();
		}
		EventSignals.fireRocket(level, source.add(0.0, ALERT_HEIGHT, 0.0), rocket, 20.0);
	}

	/**
	 * Manda o sussurro com a direção ao jogador escolhido (ou a quem encontrou o JNPC).
	 *
	 * @param server o servidor
	 * @param event  o pedido
	 * @param source onde está o pedido
	 */
	private static void whisper(MinecraftServer server, SosEvent event, Vec3 source) {
		ServerPlayer player = event.target.map(id -> server.getPlayerList().getPlayer(id)).orElse(null);
		if (player == null || player instanceof JnpcPlayer || !player.level().dimension().equals(event.spot.dimension())
				|| player.position().distanceTo(source) <= SosEvents.revealDistance(server)) {
			return; // offline, em outra dimensão ou já chegou
		}
		String text = JnpcMessages.pick(JnpcMessages.SOS_WHISPER, player.getRandom(), player.getScoreboardName());
		if (text == null) {
			return; // o host tirou as frases: sem sussurro
		}
		text = text.replace(JnpcMessages.DIRECTION_PLACEHOLDER, direction(player.position(), source));
		player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
	}

	/**
	 * A direção (8 pontos) de um ponto para outro, no texto do datapack (motivo sos_directions, na ordem:
	 * norte, nordeste, leste, sudeste, sul, sudoeste, oeste, noroeste). No Minecraft o norte é -Z e o leste +X.
	 *
	 * @param from de onde (o jogador)
	 * @param to   para onde (o pedido)
	 * @return o nome da direção
	 */
	static String direction(Vec3 from, Vec3 to) {
		double dx = to.x - from.x;
		double dz = to.z - from.z;
		// Ângulo a partir do norte, no sentido horário: atan2(leste, norte).
		double degrees = Math.toDegrees(Math.atan2(dx, -dz));
		int index = Math.floorMod((int) Math.round(degrees / 45.0), 8);
		List<String> names = JnpcMessages.list(JnpcMessages.SOS_DIRECTIONS);
		return names.size() == 8 ? names.get(index) : DEFAULT_DIRECTIONS[index];
	}

	/** Direções usadas se o datapack não tiver as 8 (o host apagou ou escreveu outra quantidade). */
	private static final String[] DEFAULT_DIRECTIONS = {"norte", "nordeste", "leste", "sudeste", "sul", "sudoeste", "oeste", "noroeste"};

	/**
	 * Tira do inventário do JNPC os foguetes gastos enquanto ele era dados (situação B). Chamado quando ele
	 * aparece no ponto do pedido. Se ele tiver menos que o contado (o jogador não pode mexer no inventário
	 * do JNPC, mas um mod poderia), tira o que houver: nunca fica negativo, nada é criado.
	 *
	 * @param jnpc  o JNPC (no mundo)
	 * @param count quantos foguetes tirar
	 */
	static void consumeRockets(JnpcPlayer jnpc, int count) {
		int left = count;
		while (left > 0) {
			int slot = EventSignals.rocketSlot(jnpc);
			if (slot < 0) {
				break;
			}
			ItemStack stack = jnpc.getInventory().getItem(slot);
			int take = Math.min(left, stack.getCount());
			stack.shrink(take);
			left -= take;
		}
		if (count > left) {
			EventSignals.logRocketsSpent(jnpc, count - left, "distress call alerts while far");
		}
	}
}
