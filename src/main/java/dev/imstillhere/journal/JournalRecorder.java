/*
 * JournalRecorder.java: o "caderno de anotações" do JNPC durante a sessão, de onde sai o Diário de
 * Expedição (Fase 6, evento 2).
 *
 * O QUE FAZ:
 *  1. COMEÇA a sessão quando o JNPC nasce depois do logout (startSessionIfNew, chamado pelo JnpcManager);
 *  2. SOMA os fatos enquanto ele trabalha, ao vivo e pela conta longe: itens que entraram na bolsa,
 *     blocos quebrados, mobs derrotados, comida, XP, lutas longe, depósitos, viagens, tarefas e a morte;
 *  3. ENCERRA a sessão no login do jogador (onPlayerLoggedIn): copia os registros dos eventos, manda a
 *     sessão para o histórico (JournalHistory) e apaga o registro em andamento.
 *
 * EXPEDIÇÃO: além da sessão, há o log da ÚLTIMA expedição (ExpeditionLog, attachment JOURNAL_EXPEDITION),
 * começado na partida e encerrado na volta para casa, na morte ou no login do jogador. Enquanto ele está
 * em andamento, cada soma vai para os dois: a sessão e o log da expedição.
 *
 * ONDE OS NÚMEROS FICAM: no attachment JOURNAL_SESSION do jogador (no .dat, junto com o inventário). Cada
 * método daqui recebe o "jogador" que está com o .dat naquele momento: o JNPC (ao vivo, ou quando a conta
 * longe é aplicada na volta ao mundo) ou o próprio jogador real (quando a conta longe é aplicada no login,
 * ver FarSimulation). Os dois leem e gravam o mesmo arquivo, então as somas nunca se perdem.
 *
 * SEM SESSÃO, NADA ACONTECE: se o registro não está ativo (ex.: um jogador real comum, ou um comando de
 * teste), as somas são ignoradas. Assim nenhum gancho precisa conferir nada antes de chamar.
 *
 * ORDEM NO LOGIN (prioridade de evento, ver ImStillHere): a conta longe (FarSimulation, prioridade HIGH)
 * ainda soma neste registro; o Pedido de Socorro (SosEvents, prioridade normal) ainda pode deixar um
 * registro de evento ("o jogador entrou no meio"). Por isso o encerramento roda com prioridade LOW, depois
 * de todos eles.
 *
 * ÁRVORE PELA METADE: duas origens. (1) A árvore que o JNPC cortava ao vivo (TreeCut, no .dat): o login
 * apaga a anotação (a árvore fica para o jogador), então o JnpcManager a passa para cá ANTES de apagar
 * (onTreeCutLeft). (2) A árvore grande que a patrulha tira aos poucos na volta do longe (FarCatchUp): ela
 * fica só na memória, então é anotada quando começa a sair e desanotada quando acaba (onBigTreeStarted e
 * onBigTreeFinished); o que sobrar anotado no fim da sessão ficou pela metade.
 *
 * AVISOS: cada aviso do chat (OwnerNotices) também é copiado para a sessão (onNotice), para o Diário ter
 * uma seção "Avisos" com os mesmos textos (decisão do usuário em 2026-12-10).
 *
 * CONEXÕES: chamado por JnpcManager (começo, viagens e árvore do login), OwnerNotices (avisos), FarCatchUp
 * (árvore grande), ExpeditionBag (itens, blocos, mobs, XP), FarWork,
 * FarCombat, FarDeposit, FarCatchUp e PlantPicking (itens), FarClock (tempo e lutas longe), ExpeditionChest
 * (depósitos), JnpcHunger (comida), JnpcBrain (tarefas) e JnpcDeath (morte). O livro é montado a partir do
 * histórico (etapa 6 do evento 2).
 */
package dev.imstillhere.journal;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.EventRecord;
import dev.imstillhere.data.ExpeditionLog;
import dev.imstillhere.data.ExpeditionState;
import dev.imstillhere.data.JournalHistory;
import dev.imstillhere.data.JournalSession;
import dev.imstillhere.data.ModAttachments;
import dev.imstillhere.data.TreeCut;
import dev.imstillhere.event.EventRules;
import dev.imstillhere.jnpc.JnpcPlayer;
import dev.imstillhere.task.JnpcTask;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Anotações da sessão do JNPC para o Diário (só métodos estáticos).
 */
public final class JournalRecorder {

	/**
	 * Ticks num dia do Minecraft (20 ticks por segundo x 20 minutos). Usado para o "Dia N" do cabeçalho
	 * do Diário, como o jogo conta os dias no relógio do mundo principal.
	 */
	private static final long TICKS_PER_DAY = 24_000L;

	/** Ticks por minuto (20 por segundo): converte events.journal_min_minutes. */
	private static final double TICKS_PER_MINUTE = 1200.0;

	/** Só métodos estáticos: ninguém cria um JournalRecorder. */
	private JournalRecorder() {
	}

	// ------------------------------------------------------------------------------------------
	// Começo e fim
	// ------------------------------------------------------------------------------------------

	/**
	 * Começa o registro de uma sessão, se ainda não há um desta sessão. Chamado pelo JnpcManager toda vez
	 * que o JNPC nasce: depois do logout (sessão nova), na volta do "longe" e depois de um reinício (a
	 * mesma sessão continua, porque o número dela, o createdAtMillis da ficha, não muda).
	 *
	 * @param jnpc      o JNPC que acabou de nascer
	 * @param sessionId o número da sessão (createdAtMillis da ficha do JNPC)
	 */
	public static void startSessionIfNew(ServerPlayer jnpc, long sessionId) {
		JournalSession current = jnpc.getData(ModAttachments.JOURNAL_SESSION.get());
		if (current.active() && current.sessionId() == sessionId) {
			return; // a mesma sessão continua: os contadores ficam
		}
		if (current.active()) {
			// Não deveria acontecer (o login sempre encerra a sessão). Se acontecer (ex.: um .dat antigo
			// restaurado à mão), a sessão velha é descartada: contar os fatos dela como desta seria errado.
			ImStillHere.LOGGER.warn("Journal of {}: discarding unfinished session {} (new session {})", jnpc.getScoreboardName(),
					current.sessionId(), sessionId);
		}
		MinecraftServer server = jnpc.level().getServer();
		long now = server.overworld().getGameTime();
		// Dia do Minecraft pelo relógio do dia do mundo principal (o mesmo que /time query day), a partir do Dia 1.
		long day = jnpc.level().getDayTime() / TICKS_PER_DAY + 1L;
		// Semente do sorteio dos trechos: fixa para a sessão inteira, para o mesmo texto sair a cada login.
		long seed = jnpc.getRandom().nextLong();
		jnpc.setData(ModAttachments.JOURNAL_SESSION.get(), JournalSession.start(sessionId, seed, Math.max(1L, now), day));
		ImStillHere.LOGGER.info("Journal of {}: session {} started (day {})", jnpc.getScoreboardName(), sessionId, day);
	}

	/**
	 * Evento "jogador entrou" (prioridade LOW, ver o cabeçalho): encerra a sessão do JNPC e a manda para o
	 * histórico do Diário. Sessões mais curtas que events.journal_min_minutes são descartadas (o livro
	 * anterior fica como está).
	 *
	 * <p>CRASH: o encerramento só muda attachments do jogador, gravados no .dat. Se o servidor cair antes
	 * de gravar, o próximo login encontra a sessão ainda aberta e faz o mesmo encerramento de novo.
	 *
	 * @param event o evento do NeoForge
	 */
	public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		if (event.getEntity() instanceof ServerPlayer player && !(player instanceof JnpcPlayer)) {
			finish(player);
		}
	}

	/**
	 * Encerra a sessão em andamento do jogador (ver {@link #onPlayerLoggedIn}).
	 *
	 * @param player o jogador real que entrou
	 * @return a sessão encerrada e guardada no histórico, ou {@code null} se não havia sessão ou ela foi
	 *         curta demais
	 */
	public static @Nullable JournalSession finish(ServerPlayer player) {
		JournalSession session = player.getData(ModAttachments.JOURNAL_SESSION.get());
		if (!session.active()) {
			return null;
		}
		MinecraftServer server = player.level().getServer();
		// Os registros dos eventos ficam nos dados do mundo (EventSavedData), porque os eventos longe são
		// decididos sem entidade; aqui são copiados para a sessão, que vai para o .dat do jogador.
		List<EventRecord> events = EventRules.state(server, player.getUUID(), session.sessionId()).records();
		session.finish(server.overworld().getGameTime(), events);
		player.removeData(ModAttachments.JOURNAL_SESSION.get());
		// Expedição ainda em andamento no login: o jogador voltou antes do JNPC (a expedição já foi encerrada
		// e o jogador posto na base por ExpeditionPlaces.onOwnerLogin, que roda antes, com prioridade HIGH).
		ExpeditionLog log = expedition(player);
		if (log != null) {
			log.end(server.overworld().getGameTime(), ExpeditionLog.INTERRUPTED);
		}
		double minimum = ImStillHereConfig.EVENTS_JOURNAL_MIN_MINUTES.get() * TICKS_PER_MINUTE;
		if (session.durationTicks() < minimum) {
			ImStillHere.LOGGER.info("Journal of {}: session {} lasted {} tick(s), shorter than the minimum; not recorded",
					player.getScoreboardName(), session.sessionId(), session.durationTicks());
			return null;
		}
		JournalHistory history = player.getData(ModAttachments.JOURNAL_HISTORY.get())
				.withSession(session, ImStillHereConfig.EVENTS_JOURNAL_SESSIONS.get());
		player.setData(ModAttachments.JOURNAL_HISTORY.get(), history);
		ImStillHere.LOGGER.info("Journal of {}: session {} recorded as edition {} ({} min, {} item(s), {} block(s), {} kill(s), {} event(s){})",
				player.getScoreboardName(), session.sessionId(), history.edition(), session.durationTicks() / 1200L,
				session.items().total(), session.totals().blocks, session.kills().total(), events.size(),
				session.death().isPresent() ? ", died" : "");
		// O livro é montado pelo histórico e entregue (ou fica pendente com o inventário cheio).
		JournalBook.deliver(player);
		return session;
	}

	// ------------------------------------------------------------------------------------------
	// Somas (ganchos espalhados pelo mod)
	// ------------------------------------------------------------------------------------------

	/**
	 * A sessão ativa do jogador, ou {@code null} sem sessão (as somas são ignoradas).
	 *
	 * @param player o JNPC ou o jogador que está com o .dat
	 * @return a sessão (muda no lugar), ou {@code null}
	 */
	private static JournalSession active(ServerPlayer player) {
		JournalSession session = player.getData(ModAttachments.JOURNAL_SESSION.get());
		return session.active() ? session : null;
	}

	/**
	 * O log da expedição em andamento, ou {@code null} se não há expedição acontecendo agora.
	 *
	 * @param player o JNPC ou o jogador que está com o .dat
	 * @return o log (muda no lugar), ou {@code null}
	 */
	private static ExpeditionLog expedition(ServerPlayer player) {
		ExpeditionLog log = player.getData(ModAttachments.JOURNAL_EXPEDITION.get());
		return log.inProgress() ? log : null;
	}

	/**
	 * Itens que ENTRARAM na bolsa vindos do trabalho (coleta, caça, lutas, baús da expedição). Só o que
	 * entrou conta: o que não coube e caiu no chão não é do JNPC. Não chame para itens que só voltam para
	 * a bolsa (blocos da torre, mudas que sobraram do plantio), que já foram contados quando entraram.
	 *
	 * @param player  quem tem a bolsa
	 * @param item    o item (só o tipo importa)
	 * @param entered quantos entraram
	 */
	public static void onItemsGathered(ServerPlayer player, ItemStack item, int entered) {
		JournalSession session = active(player);
		if (session != null && entered > 0 && !item.isEmpty()) {
			session.items().add(item.getItem().builtInRegistryHolder().getRegisteredName(), entered);
		}
		ExpeditionLog log = expedition(player);
		if (log != null && entered > 0 && !item.isEmpty()) {
			log.items().add(item.getItem().builtInRegistryHolder().getRegisteredName(), entered);
		}
	}

	/**
	 * Blocos quebrados pelo JNPC (ao vivo ou pela conta longe).
	 *
	 * @param player quem quebrou
	 * @param count  quantos
	 */
	public static void onBlocksBroken(ServerPlayer player, int count) {
		JournalSession session = active(player);
		if (session != null && count > 0) {
			session.totals().blocks += count;
		}
		ExpeditionLog log = expedition(player);
		if (log != null && count > 0) {
			log.totals().blocks += count;
		}
	}

	/**
	 * Um mob derrotado ao vivo pelo JNPC.
	 *
	 * @param player o JNPC
	 * @param type   o tipo do mob
	 */
	public static void onKill(ServerPlayer player, EntityType<?> type) {
		JournalSession session = active(player);
		if (session != null) {
			session.kills().add(type.builtInRegistryHolder().getRegisteredName(), 1);
		}
		ExpeditionLog log = expedition(player);
		if (log != null) {
			log.kills().add(type.builtInRegistryHolder().getRegisteredName(), 1);
		}
	}

	/**
	 * Mobs derrotados pela conta longe (lutas e caça).
	 *
	 * @param player quem tem o .dat
	 * @param id     o id do tipo do mob
	 * @param count  quantos
	 */
	public static void onKills(ServerPlayer player, ResourceLocation id, int count) {
		JournalSession session = active(player);
		if (session != null && count > 0) {
			session.kills().add(id.toString(), count);
		}
		ExpeditionLog log = expedition(player);
		if (log != null && count > 0) {
			log.kills().add(id.toString(), count);
		}
	}

	/**
	 * Comida comida pelo JNPC (cada unidade).
	 *
	 * @param player o JNPC ou o jogador (conta longe)
	 * @param count  quantas unidades
	 */
	public static void onFoodEaten(ServerPlayer player, int count) {
		JournalSession session = active(player);
		if (session != null && count > 0) {
			session.totals().food += count;
		}
		ExpeditionLog log = expedition(player);
		if (log != null && count > 0) {
			log.totals().food += count;
		}
	}

	/**
	 * XP que entrou na bolsa.
	 *
	 * @param player quem tem a bolsa
	 * @param points os pontos
	 */
	public static void onXp(ServerPlayer player, int points) {
		JournalSession session = active(player);
		if (session != null && points > 0) {
			session.totals().xp += points;
		}
		ExpeditionLog log = expedition(player);
		if (log != null && points > 0) {
			log.totals().xp += points;
		}
	}

	/**
	 * Uma sessão longe aplicada (FarClock.catchUp): o tempo como "só dados", as lutas e os mobs derrotados
	 * nelas.
	 *
	 * @param player o JNPC que voltou ou o jogador que entrou
	 * @param ticks  o tempo longe
	 * @param fights quantas lutas
	 * @param kills  os mobs derrotados, por tipo
	 */
	public static void onFarSession(ServerPlayer player, long ticks, int fights, Map<ResourceLocation, Integer> kills) {
		JournalSession session = active(player);
		if (session == null) {
			return;
		}
		session.addFarTicks(ticks);
		session.totals().farFights += Math.max(0, fights);
		kills.forEach((id, count) -> session.kills().add(id.toString(), count));
		ExpeditionLog log = expedition(player);
		if (log != null) {
			log.totals().farFights += Math.max(0, fights);
			kills.forEach((id, count) -> log.kills().add(id.toString(), count));
		}
	}

	/**
	 * Um depósito no Baú de Expedição (ou num baú temporário) que guardou algum item.
	 *
	 * @param player    quem tem a bolsa
	 * @param deposited quantos itens foram guardados (0: nada é contado)
	 * @param temporary {@code true} se foi num baú temporário (ao lado do Baú de Expedição cheio ou recusado):
	 *                  conta só os itens, à parte, e não conta como uma ida ao baú (é a mesma viagem)
	 */
	public static void onDeposit(ServerPlayer player, int deposited, boolean temporary) {
		if (deposited <= 0) {
			return;
		}
		JournalSession session = active(player);
		if (session != null) {
			count(session.totals(), deposited, temporary);
		}
		ExpeditionLog log = expedition(player);
		if (log != null) {
			count(log.totals(), deposited, temporary);
		}
	}

	/**
	 * Soma um depósito nos totais (da sessão ou do log da expedição).
	 *
	 * @param totals    os totais
	 * @param deposited quantos itens foram guardados
	 * @param temporary {@code true} se foi num baú temporário
	 */
	private static void count(JournalSession.Totals totals, int deposited, boolean temporary) {
		if (temporary) {
			totals.temporaryItems += deposited;
		} else {
			totals.deposits++;
			totals.depositedItems += deposited;
		}
	}

	/**
	 * Uma viagem pela conta começou.
	 *
	 * @param player o JNPC
	 * @param kind   "home" (volta para casa), "deposit" (ida ao Baú de Expedição e volta) ou
	 *               "expedition" (ida ao lugar da expedição)
	 */
	public static void onTrip(ServerPlayer player, String kind) {
		JournalSession session = active(player);
		if (session != null) {
			session.trips().add(kind, 1);
		}
	}

	/**
	 * Uma tarefa do livro To Do List começou. Conta uma vez por sessão (cada volta do "longe" recomeça a
	 * tarefa, e isso não é uma tarefa nova).
	 *
	 * @param player o JNPC
	 * @param task   a tarefa
	 */
	public static void onTaskStarted(ServerPlayer player, JnpcTask task) {
		JournalSession session = active(player);
		if (session != null) {
			session.tasks().mark(taskKey(task));
		}
	}

	/**
	 * A chave de uma tarefa no registro: o tipo e, quando há, o alvo (ex.: "gather:minerar:ferro").
	 *
	 * @param task a tarefa
	 * @return a chave
	 */
	private static String taskKey(JnpcTask task) {
		// "switch" com "pattern matching": cada "case" já dá a tarefa com o tipo certo.
		return switch (task) {
			case JnpcTask.Patrol patrol -> "patrol";
			case JnpcTask.Follow follow -> "follow:" + follow.targetName();
			case JnpcTask.Gather gather -> "gather:" + gather.verb() + ":" + gather.target();
			case JnpcTask.Hunt hunt -> "hunt:" + hunt.target();
			case JnpcTask.Expedition expedition -> "expedition:" + expedition.target();
		};
	}

	/**
	 * Copia para a sessão um aviso deixado para o jogador (OwnerNotices.add). O chat continua igual.
	 *
	 * @param player o JNPC ou o jogador que está com o .dat
	 * @param text   o texto do aviso
	 */
	public static void onNotice(ServerPlayer player, String text) {
		JournalSession session = active(player);
		if (session != null) {
			session.addNotice(text, ImStillHereConfig.GATHER_MAX_NOTICES.get());
		}
	}

	/**
	 * Uma árvore grande começou a sair aos poucos na patrulha (FarCatchUp). Fica anotada até acabar.
	 *
	 * @param jnpc  o JNPC
	 * @param base  a base da árvore (o tronco mais baixo)
	 * @param logs  quantos troncos ela tem
	 * @param block o bloco do tronco (para o nome da espécie)
	 */
	public static void onBigTreeStarted(ServerPlayer jnpc, BlockPos base, int logs, BlockState block) {
		JournalSession session = active(jnpc);
		if (session != null) {
			session.addHalfTree(new JournalSession.HalfTree(jnpc.level().dimension().location().toString(), base.immutable(),
					block.getBlock().builtInRegistryHolder().getRegisteredName(), logs));
		}
	}

	/**
	 * A árvore grande acabou de sair por inteiro: a anotação some.
	 *
	 * @param jnpc o JNPC
	 * @param base a base da árvore (a mesma de onBigTreeStarted)
	 */
	public static void onBigTreeFinished(ServerPlayer jnpc, BlockPos base) {
		JournalSession session = active(jnpc);
		if (session != null) {
			session.removeHalfTree(jnpc.level().dimension().location().toString(), base);
		}
	}

	/**
	 * O jogador entrou com uma árvore ainda anotada no TreeCut (o JNPC a cortava quando a sessão acabou).
	 * Chamado pelo JnpcManager ANTES de apagar a anotação. Os troncos que ainda estão de pé são contados
	 * se o chunk estiver carregado; senão, vale a lista anotada.
	 *
	 * @param player o jogador que entrou (com o .dat do JNPC)
	 * @param cut    a árvore anotada
	 */
	public static void onTreeCutLeft(ServerPlayer player, TreeCut cut) {
		JournalSession session = active(player);
		if (session == null || cut.isEmpty()) {
			return;
		}
		ServerLevel level = player.level().getServer().getLevel(cut.dimension());
		int standing = 0;
		BlockPos base = null;
		String block = "";
		for (BlockPos pos : cut.logs()) {
			if (level != null && level.isLoaded(pos)) {
				BlockState state = level.getBlockState(pos);
				if (!state.is(BlockTags.LOGS)) {
					continue; // este tronco já saiu
				}
				if (block.isEmpty()) {
					block = state.getBlock().builtInRegistryHolder().getRegisteredName();
				}
			}
			standing++;
			if (base == null || pos.getY() < base.getY()) {
				base = pos;
			}
		}
		if (base == null) {
			return; // nenhum tronco de pé: a árvore acabou, não ficou pela metade
		}
		session.addHalfTree(new JournalSession.HalfTree(cut.dimension().location().toString(), base.immutable(), block, standing));
	}

	/**
	 * Uma expedição começou (ExpeditionBehavior.tryStart, com o destino escolhido): começa o log dela,
	 * sobrescrevendo o da expedição anterior (só a última fica).
	 *
	 * @param jnpc        o JNPC
	 * @param state       o andamento recém-criado (lugar e terras desconhecidas)
	 * @param destination para onde ele vai
	 * @param distance    a distância do destino até a base, em blocos (0 se não deu para medir)
	 */
	public static void onExpeditionStarted(ServerPlayer jnpc, ExpeditionState state, GlobalPos destination, int distance) {
		JournalSession session = active(jnpc);
		if (session == null) {
			return; // sem sessão (não deveria acontecer com um JNPC): nada a contar no Diário
		}
		String kind = state.place().map(place -> place.kind()).orElse("");
		String id = state.place().map(place -> place.id().toString()).orElse("");
		jnpc.setData(ModAttachments.JOURNAL_EXPEDITION.get(), ExpeditionLog.start(session.sessionId(),
				jnpc.level().getServer().overworld().getGameTime(), kind, id, state.unknown(),
				destination.dimension().location().toString(), distance));
	}

	/**
	 * O trabalho no lugar da expedição acabou e o JNPC vai voltar para casa: grava o tempo trabalhado.
	 *
	 * @param jnpc   o JNPC
	 * @param worked ticks de trabalho no lugar
	 */
	public static void onExpeditionWorkDone(ServerPlayer jnpc, long worked) {
		ExpeditionLog log = expedition(jnpc);
		if (log != null) {
			log.setWorked(worked);
		}
	}

	/**
	 * O JNPC chegou em casa da expedição: o log termina como "voltou para casa". Chamado pelo
	 * ExpeditionBehavior.finishReturn (chegada no mundo) e pelo ExpeditionPlaces.onOwnerLogin (o dono
	 * entrou com o JNPC já voltando ou em casa como dados).
	 *
	 * @param jnpc o JNPC (ou o dono, no login: o .dat é o mesmo)
	 */
	public static void onExpeditionHome(ServerPlayer jnpc) {
		ExpeditionLog log = expedition(jnpc);
		if (log != null) {
			log.end(jnpc.level().getServer().overworld().getGameTime(), ExpeditionLog.HOME);
		}
	}

	/**
	 * Baús (ou areias suspeitas) do lugar da expedição sorteados pela conta longe.
	 *
	 * @param player quem tem o .dat
	 * @param count  quantos
	 */
	public static void onExpeditionChests(ServerPlayer player, int count) {
		ExpeditionLog log = expedition(player);
		if (log != null) {
			log.addChests(count);
		}
	}

	/**
	 * A morte do JNPC (JnpcDeath.punish), com quanto da bolsa sobrou.
	 *
	 * @param player      o JNPC
	 * @param killer      quem matou, em texto
	 * @param pos         onde
	 * @param kept        {@code true} com keepInventory ou lápide
	 * @param grave       {@code true} se uma lápide vai ser criada
	 * @param itemsBefore itens na bolsa antes da punição
	 * @param itemsAfter  itens depois
	 * @param xpBefore    XP da bolsa antes
	 * @param xpAfter     XP depois
	 */
	public static void onDeath(ServerPlayer player, String killer, BlockPos pos, boolean kept, boolean grave, int itemsBefore,
			int itemsAfter, int xpBefore, int xpAfter) {
		JournalSession session = active(player);
		if (session != null) {
			session.setDeath(new JournalSession.Death(killer, player.level().dimension().location().toString(), pos.immutable(),
					kept, grave, itemsBefore, itemsAfter, xpBefore, xpAfter));
		}
		ExpeditionLog log = expedition(player);
		if (log != null) {
			log.end(player.level().getServer().overworld().getGameTime(), ExpeditionLog.DIED);
		}
	}
}
