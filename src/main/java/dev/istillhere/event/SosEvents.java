/*
 * SosEvents.java: o Pedido de Socorro (Fase 6, evento 1): nascimento, andamento e fim.
 *
 * A IDEIA (decisões do usuário, 2026-12-09; PROXIMOS_PASSOS.md, Fase 6, evento 1): o JNPC estava longe,
 * no meio da viagem ou do trabalho, e foi emboscado; um jogador por perto pode ajudar. O pedido nasce
 * como DADOS (SosEvent); só quando um jogador real chega perto o JNPC e os monstros aparecem.
 *
 * O CICLO DE UM PEDIDO:
 *   nasce (situação A no encontro, B no sorteio longe) → WAITING (dados; expira se ninguém chegar)
 *   → alguém chega à distância de revelação → ACTIVE (emboscada no mundo, luta real)
 *   → fim: sucesso, morte do JNPC, abandono, jogador do JNPC entrando, expirado ou cancelado.
 * Todo fim passa por end(): tira o pedido da lista e deixa o registro para o Diário de Expedição.
 *
 * MONSTROS DA EMBOSCADA: marcados com a etiqueta de entidade AMBUSH_TAG (gravada no NBT do monstro) e
 * listados no pedido. Enquanto o pedido está ativo, eles não somem sozinhos (MobDespawnEvent); um monstro
 * com a etiqueta que aparece no mundo sem pedido ativo (ex.: depois de um reinício) é tirado do mundo.
 *
 * REINÍCIO DO SERVIDOR (decisão 14): o pedido fica gravado. Mas a luta não sobrevive a um reinício
 * (ninguém está online quando o servidor liga): pedidos ACTIVE e os da situação A (o JNPC estava no
 * mundo) são cancelados sem efeito; os da B ainda em dados continuam e expiram no prazo.
 *
 * CONEXÕES: chamado pelo JnpcManager (tick a cada 1 s, servidor ligado) e pelos eventos do NeoForge
 * registrados em IStillHere. Dados em EventSavedData; regras comuns em EventRules.
 */
package dev.istillhere.event;

import dev.istillhere.IStillHere;
import dev.istillhere.data.EventSavedData;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.MobDespawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * O Pedido de Socorro. Só métodos estáticos.
 */
public final class SosEvents {

	/** O id do evento (tabela da Fase 6): usado nos contadores, no cooldown e nos registros do Diário. */
	public static final String EVENT_ID = "sos";

	/**
	 * Etiqueta de entidade dos monstros da emboscada. ETIQUETA DE ENTIDADE ("tag" do comando /tag): um
	 * texto preso à entidade e gravado no NBT dela. Não confundir com as tags de datapack (listas de tipos).
	 */
	public static final String AMBUSH_TAG = "i_still_here.ambush";

	/** Como um pedido termina; vira o "outcome" do registro do Diário (EventRecord). */
	public enum Outcome {
		/** Todos os monstros morreram e o JNPC sobreviveu. */
		SUCCESS("success"),
		/** O JNPC morreu na luta ao vivo. */
		DIED("died"),
		/** O jogador se afastou no meio da luta; o resto virou conta longe. */
		ABANDONED("abandoned"),
		/** Ninguém chegou a tempo; nada muda para o JNPC. */
		EXPIRED("expired"),
		/** Cancelado (reinício, jogador do JNPC entrou com poucos monstros mortos, sessão acabou). */
		CANCELLED("cancelled");

		/** O texto gravado no registro. */
		final String id;

		/**
		 * @param id o texto gravado no registro
		 */
		Outcome(String id) {
			this.id = id;
		}
	}

	/** Só métodos estáticos: ninguém cria um SosEvents. */
	private SosEvents() {
	}

	/**
	 * Confere os pedidos em andamento. Chamado pelo JnpcManager uma vez por segundo.
	 *
	 * @param server o servidor
	 */
	public static void tick(MinecraftServer server) {
		EventSavedData data = EventSavedData.get(server);
		long now = server.overworld().getGameTime();
		// Cópia: end() mexe na lista.
		for (SosEvent event : List.copyOf(data.sos())) {
			if (event.phase == SosEvent.Phase.WAITING && now >= event.expiresAt) {
				// Decisão do usuário (item 8): ninguém chegou, nada muda para o JNPC.
				end(server, event, Outcome.EXPIRED, "");
			}
		}
	}

	/**
	 * Servidor ligou: cancela as lutas que não sobrevivem a um reinício (ver o cabeçalho).
	 *
	 * <p>ORDEM: registrado depois do JnpcManager.onServerStarted (que recria os JNPCs); a ordem não muda o
	 * resultado, porque aqui só a lista de pedidos é mexida.
	 *
	 * @param event evento do NeoForge
	 */
	public static void onServerStarted(ServerStartedEvent event) {
		MinecraftServer server = event.getServer();
		for (SosEvent sos : List.copyOf(EventSavedData.get(server).sos())) {
			if (sos.phase == SosEvent.Phase.ACTIVE || sos.situation == SosEvent.Situation.MEET) {
				end(server, sos, Outcome.CANCELLED, "restart");
			}
		}
	}

	/**
	 * Monstro tentando sumir (MobDespawnEvent, uma vez por tick por monstro que pode sumir): os da emboscada
	 * de um pedido ativo não somem. Monstros longe de jogadores somem sozinhos no jogo normal; sem isto,
	 * a emboscada poderia sumir com o ajudante a 48 blocos.
	 *
	 * @param event evento do NeoForge
	 */
	public static void onMobDespawn(MobDespawnEvent event) {
		Mob mob = event.getEntity();
		if (mob.entityTags().contains(AMBUSH_TAG) && mob.level().getServer() != null && isActiveAmbushMob(mob.level().getServer(), mob)) {
			event.setResult(MobDespawnEvent.Result.DENY);
		}
	}

	/**
	 * Entidade entrando no mundo: um monstro da emboscada lido do disco sem pedido ativo é tirado do mundo
	 * (decisão 14: sem monstro "eterno" depois de um reinício ou de um fim que não pôde tirá-lo).
	 *
	 * @param event evento do NeoForge (cancelar = a entidade não entra)
	 */
	public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
		if (!event.loadedFromDisk() || !(event.getEntity() instanceof Mob mob) || !mob.entityTags().contains(AMBUSH_TAG)) {
			return;
		}
		MinecraftServer server = event.getLevel().getServer();
		if (server != null && !isActiveAmbushMob(server, mob)) {
			IStillHere.LOGGER.info("Removing a leftover SOS ambush mob ({}) with no active SOS event", mob.getType().getDescriptionId());
			event.setCanceled(true);
		}
	}

	/**
	 * Jogador entrou. Se é o jogador de um JNPC com pedido ainda em dados (WAITING), o pedido é cancelado:
	 * a sessão do JNPC acabou.
	 *
	 * @param event evento do NeoForge
	 */
	public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof dev.istillhere.jnpc.JnpcPlayer) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		EventSavedData.get(server).sosOf(player.getUUID())
				.filter(sos -> sos.phase == SosEvent.Phase.WAITING)
				.ifPresent(sos -> end(server, sos, Outcome.CANCELLED, "owner_login"));
	}

	/**
	 * Diz se um monstro está na lista de um pedido ativo.
	 *
	 * @param server o servidor
	 * @param mob    o monstro
	 * @return {@code true} se ele é de uma emboscada em andamento
	 */
	static boolean isActiveAmbushMob(MinecraftServer server, Mob mob) {
		for (SosEvent event : EventSavedData.get(server).sos()) {
			if (event.phase == SosEvent.Phase.ACTIVE && event.mobs.contains(mob.getUUID())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Fim de um pedido: sai da lista e deixa o registro para o Diário de Expedição. As consequências de
	 * cada fim (recompensas, bônus, monstros que sobraram) ficam com quem chama, antes deste método.
	 *
	 * @param server  o servidor
	 * @param event   o pedido
	 * @param outcome como terminou
	 * @param detail  um detalhe para o Diário e o log (pode ser vazio)
	 */
	static void end(MinecraftServer server, SosEvent event, Outcome outcome, String detail) {
		EventSavedData.get(server).removeSos(event);
		EventRules.addRecord(server, event.jnpc, event.session, EVENT_ID, outcome.id, detail);
		IStillHere.LOGGER.info("SOS event of the JNPC {} ended: {} {}", event.jnpc, outcome.id, detail);
	}
}
