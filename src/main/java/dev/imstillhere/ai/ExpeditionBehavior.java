/*
 * ExpeditionBehavior.java: a linha "expedição" do livro (Fase 5, pedido do usuário em 2026-12-07).
 *
 * A EXPEDIÇÃO É QUASE TODA FEITA PELA CONTA (decisão do usuário: "vira dados e viaja pela conta"):
 *  1. PARTIDA (este arquivo): escolhe o destino (o lugar desbloqueado mais perto da base, ou as terras
 *     desconhecidas), grava o andamento (ExpeditionState, no .dat) e pede a viagem ao JnpcManager. O
 *     JNPC some do mundo e a ficha vira "viajando" até o lugar (a mesma viagem da volta para casa, com
 *     fome de andar e risco depois de far.travel_safe_minutes).
 *  2. NO LUGAR (FarClock, FarWork): chegando, ele fica longe, só dados, trabalhando por
 *     expedition.work_minutes. Rendimento por valor esperado: blocos, animais e baús da foto do lugar
 *     (ExpeditionPlaces), com a dificuldade e a recompensa do lugar; lutas pelo perigo do lugar.
 *  3. FIM DO TRABALHO: o FarClock prevê a hora (End.EXPEDITION_DONE); nessa hora o JNPC volta ao mundo
 *     por um instante, no lugar, e este comportamento o manda para casa (ReturnHomeBehavior, que o faz
 *     sumir e viajar, porque não há ninguém perto).
 *  4. CHEGADA EM CASA (JnpcBrain.resumeAt): guarda a bolsa no Baú de Expedição e segue o livro.
 *
 * Se um jogador real chegar perto do lugar enquanto o JNPC trabalha lá, o JNPC volta ao mundo ali e
 * fica parado, olhando em volta (TODO(fase7): trabalhar ao vivo no lugar). Quando o jogador sai, ele
 * volta a ser só dados e o trabalho continua de onde parou (ExpeditionState.worked).
 *
 * PEDIDOS PARA DEPOIS (usuário, 2026-12-07; detalhes e perguntas em aberto no PROXIMOS_PASSOS.md,
 * "Expedição longa, com diário e log"):
 *  - Feito na Fase 6 (evento 2): o log gravado da expedição (só o da última; a próxima sobrescreve), em
 *    ExpeditionLog, começado aqui na partida e encerrado na volta para casa (JournalRecorder). O Diário
 *    de Expedição o conta como uma aventura resumida.
 *  - TODO(futuro): expedição sempre como a última tarefa do livro, mais longa, podendo encher o
 *    inventário inteiro, e esvaziar o inventário no Baú de Expedição antes de partir.
 *
 * CONEXÕES: criado pelo JnpcBrain.createBehavior; usa ExpeditionPlaces (lugares) e
 * JnpcManager.requestExpedition (viagem de ida).
 */
package dev.imstillhere.ai;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.data.ExpeditionPlace;
import dev.imstillhere.data.ExpeditionState;
import dev.imstillhere.data.ModAttachments;
import dev.imstillhere.jnpc.ExpeditionPlaces;
import dev.imstillhere.jnpc.JnpcManager;
import dev.imstillhere.jnpc.JnpcPlayer;
import dev.imstillhere.journal.JournalRecorder;
import dev.imstillhere.task.JnpcTask;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.GlobalPos;

/**
 * Comportamento da linha "expedição".
 */
public final class ExpeditionBehavior implements JnpcBehavior {

	/** O que o JNPC está fazendo, para o /ish list e o radar. */
	private final String description;

	/**
	 * Cria o comportamento (só por {@link #tryStart}).
	 *
	 * @param description o texto do describe
	 */
	private ExpeditionBehavior(String description) {
		this.description = description;
	}

	/**
	 * Começa (ou continua) a expedição da linha {@code index}.
	 *
	 * <p>Três casos, pelo andamento gravado no .dat:
	 * <ul>
	 *   <li>trabalho acabado (DONE): passa a "voltando" e devolve a volta para casa;</li>
	 *   <li>em curso (GOING) e o JNPC já está no lugar: fica ali, parado (um jogador chegou perto);</li>
	 *   <li>em curso (GOING) e o JNPC apareceu num Pedido de Socorro da situação B (fora do lugar): continua a
	 *       mesma expedição; pede a "viagem" ao lugar, que vira a volta aos dados no lugar de antes depois da
	 *       emboscada (JnpcManager.processTravelRequests);</li>
	 *   <li>nenhum (ou de outra linha), ou em curso mas o JNPC não está no lugar (ex.: reinício antes da
	 *       viagem): escolhe o destino e pede a viagem.</li>
	 * </ul>
	 *
	 * @param brain o cérebro
	 * @param index a linha do livro
	 * @param task  a tarefa
	 * @return o comportamento (nunca {@code null}: a expedição sempre pode começar, no pior caso às terras
	 *         desconhecidas)
	 */
	static JnpcBehavior tryStart(JnpcBrain brain, int index, JnpcTask.Expedition task) {
		JnpcPlayer jnpc = brain.jnpc();
		ExpeditionState state = jnpc.getData(ModAttachments.EXPEDITION_STATE);
		if (state.active() && state.line() == index) {
			if (state.phase() == ExpeditionState.Phase.DONE) {
				jnpc.setData(ModAttachments.EXPEDITION_STATE, state.withPhase(ExpeditionState.Phase.RETURNING));
				JournalRecorder.onExpeditionWorkDone(jnpc, state.worked()); // log da expedição (Diário)
				ImStillHere.LOGGER.info("JNPC of {} finished its expedition; going home", jnpc.getScoreboardName());
				return new ReturnHomeBehavior(index + 1);
			}
			if (state.phase() == ExpeditionState.Phase.GOING && state.destination().isPresent()
					&& ExpeditionPlaces.atDestination(jnpc, state.destination().get())) {
				return new ExpeditionBehavior("em expedição (" + where(state) + "), parado porque há alguém por perto");
			}
			// Fase 6, fechamento (achado no teste): o JNPC que trabalhava longe numa expedição apareceu num Pedido de
			// Socorro perto de um jogador (situação B). Sem este caso, ele escolhia o destino de novo (zerando o
			// trabalho feito, e nas terras desconhecidas até sorteando outro lugar) e fazia uma viagem de verdade
			// do ponto do pedido até o lugar. A regra é voltar a ser dados no lugar de antes, sem viagem.
			if (state.phase() == ExpeditionState.Phase.GOING && state.destination().isPresent()
					&& dev.imstillhere.event.SosEvents.restoreFor(jnpc.level().getServer(), jnpc.getUUID()).isPresent()) {
				JnpcManager.requestExpedition(jnpc, state.destination().get());
				return new ExpeditionBehavior("em expedição (" + where(state) + "), num Pedido de Socorro: volta ao lugar depois da luta");
			}
		}
		// Escolhe o destino.
		Optional<ExpeditionPlace> place = Optional.empty();
		boolean unknown = true;
		if (!task.isUnknown()) {
			List<ExpeditionPlace> found = ExpeditionPlaces.find(jnpc, task.target());
			if (found.isEmpty()) {
				// O livro é conferido ao ser editado (ToDoListBook), mas um livro antigo, ou um lugar que
				// saiu da lista (limite expedition.max_places), cai aqui: vira terras desconhecidas.
				ImStillHere.LOGGER.info("JNPC of {}: expedition target \"{}\" is not unlocked; going to unknown lands",
						jnpc.getScoreboardName(), task.target());
			} else {
				place = Optional.of(ExpeditionPlaces.nearest(jnpc, found));
				unknown = false;
			}
		}
		if (unknown) {
			// Terras desconhecidas: um lugar real sorteado do catálogo do mundo (qualquer lugar que algum
			// jogador já pisou). Catálogo vazio: um ponto sorteado longe da base, só com lutas.
			place = ExpeditionPlaces.pickUnknown(jnpc);
		}
		GlobalPos destination = place.map(ExpeditionPlace::pos).orElseGet(() -> ExpeditionPlaces.unknownDestination(jnpc));
		ExpeditionState going = new ExpeditionState(index, place, Optional.of(destination), ExpeditionState.Phase.GOING, 0L, unknown, false,
				java.util.Map.of(), java.util.Map.of());
		jnpc.setData(ModAttachments.EXPEDITION_STATE, going);
		// Diário de Expedição (Fase 6): começa o log desta expedição, com a distância do destino até a base.
		JournalRecorder.onExpeditionStarted(jnpc, going, destination, ExpeditionPlaces.distanceFromHome(jnpc, destination));
		ImStillHere.LOGGER.info("JNPC of {} leaves on an expedition to {} at {} in {}", jnpc.getScoreboardName(), where(going),
				destination.pos().toShortString(), destination.dimension().location());
		// A viagem acontece no fim do tick (JnpcManager): tirar um jogador do mundo no meio do tick dele
		// é arriscado. Até lá, este comportamento não faz nada.
		JnpcManager.requestExpedition(jnpc, destination);
		return new ExpeditionBehavior("partindo em expedição (" + where(going) + ")");
	}

	/**
	 * Nome do destino para os textos.
	 *
	 * @param state o andamento
	 * @return o ID do lugar, ou "terras desconhecidas" (com o lugar sorteado, se houver)
	 */
	private static String where(ExpeditionState state) {
		if (state.unknown()) {
			// O lugar sorteado aparece entre parênteses (comandos de debug e log): o jogador vê "terras
			// desconhecidas" no livro, mas o host precisa saber para onde o JNPC foi.
			return state.place().map(place -> "terras desconhecidas: " + place.id()).orElse("terras desconhecidas");
		}
		return state.place().map(place -> place.id().toString()).orElse("terras desconhecidas");
	}

	/**
	 * Nada a fazer a cada tick: a viagem e o trabalho são feitos pela conta. Parado no lugar, o JNPC só
	 * espera o jogador ir embora (a FarSimulation o tira do mundo).
	 *
	 * @param brain o cérebro
	 */
	@Override
	public void tick(JnpcBrain brain) {
	}

	/**
	 * O estado em palavras, para os comandos de debug e o radar.
	 *
	 * @return a descrição dada na criação (ex.: "partindo em expedição (village_taiga)")
	 */
	@Override
	public String describe() {
		return this.description;
	}

	/**
	 * Folga base (blocos, na horizontal, mesma dimensão) para o JNPC que volta de uma expedição contar como
	 * "em casa" ao reaparecer no mundo. A ela se soma o dobro do espalhamento do spawn (ver
	 * {@link #returningAwayFromHome}). Mais longe que isso, ele ainda está no caminho e anda até a base.
	 * Para mudar: edite este valor (não está na config porque é uma margem técnica, não uma regra de jogo).
	 */
	private static final double HOME_FINISH_DISTANCE = 16.0;

	/**
	 * JNPCs que acabaram de ser encontrados no caminho de casa (FarSimulation.meetOnTheWay avisa ANTES de
	 * fazê-los nascer). Nesse caso sabemos que ele está no caminho, seja qual for a distância: o aviso é lido
	 * e apagado no primeiro {@link #returningAwayFromHome}. Só na memória: um reinício no meio não importa,
	 * porque o aviso dura um instante (entre o pedido e o nascimento, no mesmo tick).
	 */
	private static final Set<UUID> MET_ON_THE_WAY = new HashSet<>();

	/**
	 * Avisa que o JNPC vai nascer no meio da viagem para casa, encontrado por um jogador (chamado pelo
	 * FarSimulation.meetOnTheWay logo antes do JnpcManager.spawn).
	 *
	 * @param uuid o JNPC
	 */
	public static void expectMetOnTheWay(UUID uuid) {
		MET_ON_THE_WAY.add(uuid);
	}

	/**
	 * Apaga o aviso de {@link #expectMetOnTheWay} se ninguém o leu (o JNPC não nasceu, ou nasceu sem
	 * expedição voltando).
	 *
	 * @param uuid o JNPC
	 */
	public static void clearMetOnTheWay(UUID uuid) {
		MET_ON_THE_WAY.remove(uuid);
	}

	/**
	 * Diz se o JNPC voltava de uma expedição e ainda está LONGE da base (chamado pelo JnpcBrain.chooseTask,
	 * antes do {@link #finishReturn}). Acontece quando ele reaparece no meio do caminho: um jogador o
	 * encontrou na viagem para casa (FarSimulation), ou ele virou dados andando para casa e voltou ao mundo
	 * ali. Nesses casos a expedição ainda não acabou: ele precisa andar até a base primeiro.
	 *
	 * <p>Correção de 2026-12-13 (achado no teste do port para a 1.21.1, mas o código era o mesmo na 26.1.2):
	 * antes, ao reaparecer no caminho, ele se dava por "em casa" ali mesmo e ia direto guardar a bolsa. A
	 * chegada à base nunca era avisada, e o Retorno triunfal (evento 9) nunca acontecia nesse caso.
	 *
	 * <p>Como saber se ele está longe? Três casos, nesta ordem:
	 * <ol>
	 *   <li>acabou de chegar pela volta para casa (ReturnHomeBehavior, {@code reachedHome}): está em casa;</li>
	 *   <li>foi encontrado no caminho ({@link #expectMetOnTheWay}): está longe;</li>
	 *   <li>nos outros (voltou ao mundo depois de virar dados, ou chegou da viagem): pela distância. ARMADILHA:
	 *       sem cama, a base é o spawn do mundo com o espalhamento do jogo (gamerule spawnRadius, 10 blocos no
	 *       padrão), e cada cálculo da base sorteia um ponto diferente nesse quadrado. Dois sorteios podem
	 *       ficar a quase 3 vezes o raio um do outro; por isso a folga é {@link #HOME_FINISH_DISTANCE} mais o
	 *       dobro do raio (achado no teste: com só 16 blocos, um JNPC que acabara de chegar à base "estava
	 *       longe" e andou de novo).</li>
	 * </ol>
	 *
	 * @param brain       o cérebro
	 * @param reachedHome {@code true} se o resumeAt veio da chegada da volta para casa
	 * @return {@code true} se há uma expedição voltando e o JNPC ainda está no caminho
	 */
	static boolean returningAwayFromHome(JnpcBrain brain, boolean reachedHome) {
		JnpcPlayer jnpc = brain.jnpc();
		boolean met = MET_ON_THE_WAY.remove(jnpc.getUUID());
		ExpeditionState state = jnpc.getData(ModAttachments.EXPEDITION_STATE);
		if (!state.active() || state.phase() != ExpeditionState.Phase.RETURNING || reachedHome) {
			return false;
		}
		if (met) {
			return true;
		}
		HomePoint home = brain.home();
		double margin = HOME_FINISH_DISTANCE + 2.0 * jnpc.server.getSpawnRadius(home.level());
		return home.horizontalDistanceTo(jnpc) > margin;
	}

	/**
	 * A linha do livro da expedição que está voltando para casa (para o cérebro retomar a SEGUINTE).
	 *
	 * @param brain o cérebro
	 * @return a linha, ou -1 se não há expedição voltando
	 */
	static int returningLine(JnpcBrain brain) {
		ExpeditionState state = brain.jnpc().getData(ModAttachments.EXPEDITION_STATE);
		return state.active() && state.phase() == ExpeditionState.Phase.RETURNING ? state.line() : -1;
	}

	/**
	 * Chegada em casa depois de uma expedição (chamado pelo JnpcBrain.resumeAt, antes de qualquer
	 * tarefa): encerra a expedição e diz qual linha do livro ela ocupava, para o cérebro guardar a bolsa e
	 * seguir da linha seguinte.
	 *
	 * @param brain o cérebro
	 * @return a linha da expedição que voltou, ou -1 se não havia expedição voltando
	 */
	static int finishReturn(JnpcBrain brain) {
		JnpcPlayer jnpc = brain.jnpc();
		ExpeditionState state = jnpc.getData(ModAttachments.EXPEDITION_STATE);
		if (!state.active() || state.phase() != ExpeditionState.Phase.RETURNING) {
			return -1;
		}
		jnpc.setData(ModAttachments.EXPEDITION_STATE, ExpeditionState.NONE);
		JournalRecorder.onExpeditionHome(jnpc); // log da expedição (Diário): voltou para casa
		ImStillHere.LOGGER.info("JNPC of {} is back home from its expedition to {}", jnpc.getScoreboardName(), where(state));
		return state.line();
	}
}
