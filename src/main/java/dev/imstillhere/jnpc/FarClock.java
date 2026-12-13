/*
 * FarClock.java: o relógio da simulação longe (Fase 4, etapa 2).
 *
 * Enquanto o JNPC é "só dados" (ver FarSimulation), nada roda no mundo. Quando ele volta (um jogador
 * chegou perto), quando o jogador entra, ou na hora prevista do fim, esta classe calcula de uma vez o que
 * o tempo passado longe teria feito com a fome dele, com as MESMAS regras de quando ele está no mundo:
 *  - custo de fome da atividade da linha atual do livro (área hunger da config: work_cost, walk_cost,
 *    hunt_wait_cost), cobrado em "cansaço" (exaustão: cada 4,0 gasta 1 de saturação ou 1 de fome);
 *  - come a comida do inventário da que enche MENOS para a que enche MAIS, quando ela cabe inteira na
 *    barra; ferido e abaixo de 18, come mesmo desperdiçando (igual ao JnpcHunger);
 *  - a vida volta como no jogo (FoodData.tick da 26.1.2): com fome 18 ou mais, 1 de vida a cada 80
 *    ticks gastando 6 de cansaço; com fome 20 e saturação, mais rápido (a cada 10 ticks);
 *  - piso da fome em hunger.starving_level (JnpcFoodData) e "sem comida" quando não sobra comida;
 *  - relógios do "sem comida" (patrulha starving_patrol_time + parado starving_idle_time) e da "bolsa
 *    cheia" (patrol.full_bag_patrol_time), com o mesmo fim de hoje: a saída de vez;
 *  - o fim por inatividade (Fase 5, etapa 5): passadas balance.inactivity_hours de sessão (WorkPace),
 *    a sessão acaba (fim INACTIVITY) e o JNPC volta só para ir embora de vez, como ao vivo.
 *
 * POR QUE "POR EVENTOS" E NÃO TICK A TICK: um JNPC pode passar horas longe (72.000 ticks por hora).
 * O cálculo pula direto de um acontecimento ao próximo (cair 1 ponto de fome, recuperar 1 de vida,
 * comer, acabar um relógio). Assim horas de simulação custam algumas centenas de passos.
 *
 * O QUE MAIS ACONTECE LONGE: lutas esperadas (etapa 4, FarCombat) e o rendimento da tarefa (etapa 6,
 * FarWork: este cálculo só conta quanto tempo o JNPC passou trabalhando na linha, em taskTicks; o
 * FarWork transforma esse tempo em itens). A linha do livro não muda longe.
 *
 * VIAGEM PARA CASA (etapa 7): a sessão longe de uma viagem começa na partida. Os primeiros
 * travel.ticks da sessão são a viagem: gastam a fome de andar (hunger.walk_cost) e não rendem trabalho.
 * Lutas só depois de far.travel_safe_minutes (numa viagem curta, só depois da chegada).
 *
 * ACAMPAMENTO (Fase 6, evento 4; CampEvent): numa noite de trabalho da expedição, sorteada com a semente
 * da sessão, o JNPC acampa até o fim da noite: não trabalha (o trabalho da expedição fica parado), não gasta
 * a fome da atividade, só 1 em cada 4 lutas sorteadas acontece (events.camp_fight_multiplier) e a vida volta
 * mais rápido e mais barata (events.camp_heal_interval_ticks, events.camp_heal_cost_factor), mesmo com a
 * fome abaixo de 18 e com a regeneração natural desligada. Como é sorteado aqui dentro, entra na previsão.
 *
 * TEMPESTADE (Fase 6, evento 5; MishapEvents): a janela gravada quando uma trovoada real pegou o JNPC no lugar
 * da expedição (StormGate). Nela o JNPC fica abrigado: não trabalha (a expedição termina mais tarde), não gasta
 * a fome da atividade, a vida volta pela regra normal e só parte das lutas sorteadas acontece
 * (events.mishap_storm_fight_multiplier). Nunca junto com o acampamento: acampado, a tempestade não conta; e o
 * sorteio da noite do acampamento espera a tempestade acabar.
 *
 * AJUDA DO GOLEM (Fase 6, evento 8; GolemHelpEvent): perto de uma vila (decidida na saída para longe e gravada
 * no GolemGate), cada luta no ponto de trabalho (fora da viagem, nunca contra dragão) pode ter um golem de ferro
 * ajudando: só uma por sessão, com o dano multiplicado por events.golem_help_damage_multiplier. Muda a vida e a
 * comida, por isso fica aqui dentro e entra na previsão do fim.
 *
 * O que fica DE FORA de propósito: efeitos de comer (ex.: o veneno do baiacu, o teleporte da fruta do
 * coro). O cálculo só soma fome e saturação, para nada acontecer "no vazio" fora do mundo.
 *
 * CONEXÕES: usado pela FarSimulation (previsão do fim ao sair do mundo e aplicação no login do jogador),
 * pelo JnpcManager (aplicação ao reaparecer e previsão no desligamento e na viagem); lê o livro com
 * ToDoListBook.readTasksQuietly e marca a sessão aplicada no attachment FAR_CLOCK_APPLIED.
 */
package dev.imstillhere.jnpc;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.ai.ContainerFood;
import dev.imstillhere.ai.JnpcHunger;
import dev.imstillhere.book.ToDoListBook;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.JnpcRecord;
import dev.imstillhere.data.ModAttachments;
import dev.imstillhere.task.JnpcTask;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodConstants;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;

/**
 * Calcula e aplica a fome do tempo passado longe. Classe só com métodos estáticos.
 */
public final class FarClock {

	/** Ticks em um minuto (o jogo roda 20 ticks por segundo). */
	private static final double TICKS_PER_MINUTE = 20.0 * 60.0;

	/**
	 * Até onde a PREVISÃO do fim olha para a frente: 30 dias de servidor ligado, em ticks. Um JNPC que
	 * não acaba nesse tempo (ex.: parado, sem tarefa, que não gasta fome) fica "sem fim previsto".
	 */
	static final long MAX_PREDICTION_TICKS = 30L * 24L * 60L * 60L * 20L;

	/** Cansaço que gasta 1 ponto de saturação ou de fome (FoodConstants.EXHAUSTION_DROP = 4,0). */
	private static final float EXHAUSTION_DROP = FoodConstants.EXHAUSTION_DROP;

	/** Maior cansaço acumulado que o jogo aceita (FoodData.addExhaustion limita em 40). */
	private static final float MAX_EXHAUSTION = 40.0F;

	/** Regeneração lenta (FoodData.tick): a cada 80 ticks, 1 de vida, custando 6 de cansaço. */
	private static final int SLOW_REGEN_TICKS = 80;

	/** Regeneração rápida (fome 20 e saturação): a cada 10 ticks, gasta até 6 de saturação. */
	private static final int FAST_REGEN_TICKS = 10;

	/** Cansaço da regeneração lenta, por ponto de vida (FoodData.tick). */
	private static final float SLOW_REGEN_EXHAUSTION = 6.0F;

	/** Só métodos estáticos: ninguém cria um FarClock. */
	private FarClock() {
	}

	/** Como uma sessão longe acabou (ou não). */
	public enum End {
		/** Não acabou: o JNPC continua. */
		NONE,
		/** Acabou por fome: patrulha e parada do "sem comida" completas. */
		STARVATION,
		/** Acabou por bolsa cheia sem onde guardar (patrol.full_bag_patrol_time completo). */
		FULL_BAG,
		/** Acabou por inatividade (Fase 5, etapa 5: balance.inactivity_hours de sessão; ver WorkPace). */
		INACTIVITY,
		/**
		 * O trabalho da expedição acabou (Fase 5: expedition.work_minutes no lugar). Não é o fim do JNPC:
		 * ele volta ao mundo por um instante, no lugar, e viaja para casa (ExpeditionBehavior).
		 */
		EXPEDITION_DONE,
		/**
		 * A vida acabou numa luta esperada (etapa 4). O cálculo deixa 1 de vida e a morte de verdade
		 * (punição, JnpcDeath) é aplicada por quem chamou: JnpcManager (JNPC voltando) ou FarSimulation
		 * (jogador entrando).
		 */
		DEATH
	}

	/**
	 * Resultado do cálculo.
	 *
	 * @param simulatedTicks quantos ticks foram calculados (menos que o pedido se acabou antes)
	 * @param food           fome final (0 a 20)
	 * @param saturation     saturação final
	 * @param exhaustion     cansaço final
	 * @param tickTimer      cronômetro da regeneração no fim
	 * @param health         vida final
	 * @param starvingTicks  relógio do "sem comida" no fim (-1 = ainda há comida)
	 * @param fullBagTicks   relógio da bolsa cheia no fim (-1 = fora do modo)
	 * @param eaten          quantas unidades foram comidas de cada espaço do inventário (comida de dentro de mochila: chave a partir de CONTAINER_KEY_BASE), na ordem
	 * @param fights         o que as lutas esperadas deixaram (etapa 4; FarCombat)
	 * @param taskTicks      quanto tempo o JNPC passou fazendo a linha do livro (sem o "sem comida" e o
	 *                       modo bolsa cheia); o FarWork transforma isso em rendimento (etapa 6)
	 * @param end            se e como a sessão acabou
	 * @param camp           o acampamento (Fase 6, evento 4), ou {@code null} se o JNPC não acampou
	 * @param storm          a tempestade (Fase 6, evento 5), ou {@code null} se o JNPC não ficou abrigado
	 * @param golem          a Ajuda do golem (Fase 6, evento 8), ou {@code null} se nenhum golem ajudou
	 */
	public record Result(long simulatedTicks, int food, float saturation, float exhaustion, int tickTimer, float health,
			double starvingTicks, double fullBagTicks, Map<Integer, Integer> eaten, FarCombat.Summary fights, long taskTicks, End end,
			dev.imstillhere.event.CampEvent.@org.jetbrains.annotations.Nullable Camp camp,
			dev.imstillhere.event.MishapEvents.@org.jetbrains.annotations.Nullable Storm storm,
			dev.imstillhere.event.GolemHelpEvent.@org.jetbrains.annotations.Nullable Help golem) {

		/** @return quantas unidades de comida foram comidas ao todo */
		public int totalEaten() {
			return this.eaten.values().stream().mapToInt(Integer::intValue).sum();
		}
	}

	/**
	 * Chave de uma comida de dentro de mochila no mapa "eaten" (Fase 5, etapa 8): a partir deste número,
	 * a chave é CONTAINER_KEY_BASE + espaço da mochila × CONTAINER_KEY_STRIDE + posição dentro dela. Abaixo
	 * dele, a chave é só o espaço do inventário (como antes). Uma mochila grande tem bem menos de
	 * CONTAINER_KEY_STRIDE posições.
	 */
	private static final int CONTAINER_KEY_BASE = 1_000_000;

	/** Ver {@link #CONTAINER_KEY_BASE}. */
	private static final int CONTAINER_KEY_STRIDE = 100_000;

	/** Uma comida do inventário, copiada para a conta (o inventário de verdade não muda no cálculo). */
	private static final class Food {
		/**
		 * Espaço do inventário, ou a chave de uma comida de dentro de mochila (ver CONTAINER_KEY_BASE).
		 * É a chave do mapa "eaten".
		 */
		final int slot;
		/** {@code true} se a comida está dentro de uma mochila (comida só depois da solta acabar). */
		final boolean packed;
		/** Quanto enche a barra de fome. */
		final int nutrition;
		/** Quanto de saturação dá. */
		final float saturation;
		/** Quantas unidades ainda sobram na conta. */
		int count;

		/**
		 * @param slot   espaço do inventário
		 * @param props  propriedades de comida do item
		 * @param count  unidades na pilha
		 */
		Food(int slot, FoodProperties props, int count) {
			this.slot = slot;
			this.packed = slot >= CONTAINER_KEY_BASE;
			this.nutrition = props.nutrition();
			this.saturation = props.saturation();
			this.count = count;
		}
	}

	// ------------------------------------------------------------------------------------------
	// Cálculo
	// ------------------------------------------------------------------------------------------

	/**
	 * Calcula, sem mudar nada no jogador, o que {@code ticks} ticks longe fariam com a fome dele.
	 *
	 * <p>O laço repete: (1) come o que puder; (2) vê se a comida acabou; (3) se chegou a hora de uma
	 * luta esperada (etapa 4, FarCombat), luta: perde vida e ganha cansaço; (4) acha o próximo
	 * acontecimento (cair um ponto, recuperar vida, acabar um relógio, a próxima luta) e pula até ele;
	 * (5) aplica o acontecimento. Para quando o tempo pedido acaba ou quando a sessão acaba (fome,
	 * bolsa cheia ou vida no fim).
	 *
	 * @param player       o jogador com o estado de partida (o JNPC, ou o jogador no login)
	 * @param record       a ficha (linha do livro, relógios do "sem comida" e da bolsa cheia, perigo)
	 * @param ticks        quantos ticks calcular
	 * @param clockAtStart relógio do dia do Overworld no começo da sessão (dia ou noite nas lutas)
	 * @return o resultado
	 */
	public static Result simulate(ServerPlayer player, JnpcRecord record, long ticks, long clockAtStart) {
		FoodData foodData = player.getFoodData();
		int food = foodData.getFoodLevel();
		float saturation = foodData.getSaturationLevel();
		float exhaustion = foodData.exhaustionLevel;
		int tickTimer = foodData.tickTimer;
		float health = player.getHealth();
		float maxHealth = player.getMaxHealth();
		double starvingTicks = record.starvingTicks();
		double fullBagTicks = record.fullBagTicks();

		int starvingLevel = ImStillHereConfig.HUNGER_STARVING_LEVEL.get();
		// Piso da fome (JnpcFoodData): nunca desce abaixo do "sem comida"; se já estava abaixo, não desce mais.
		int floor = Math.min(food, starvingLevel);
		double starvingPatrolEnd = ImStillHereConfig.HUNGER_STARVING_PATROL_TIME.get() * TICKS_PER_MINUTE;
		double starvingEnd = starvingPatrolEnd + ImStillHereConfig.HUNGER_STARVING_IDLE_TIME.get() * TICKS_PER_MINUTE;
		double fullBagEnd = ImStillHereConfig.PATROL_FULL_BAG_PATROL_TIME.get() * TICKS_PER_MINUTE;
		boolean naturalRegen = player.level().getGameRules().getBoolean(GameRules.RULE_NATURAL_REGENERATION);
		// No Pacífico o jogo não tira fome, só saturação (FoodData.tick).
		boolean peaceful = player.level().getDifficulty() == Difficulty.PEACEFUL;
		double walkRate = rate(ImStillHereConfig.HUNGER_WALK_COST.get());
		List<JnpcTask> bookTasks = ToDoListBook.readTasksQuietly(player);
		double taskRate = taskRate(bookTasks, record.taskIndex());
		// Expedição (Fase 5): o trabalho no lugar tem um limite (expedition.work_minutes, menos o que
		// sessões anteriores da mesma expedição já fizeram). Outras tarefas não têm (MAX_VALUE).
		int runningLine = runningLine(bookTasks, record.taskIndex());
		long workLimit = runningLine >= 0 && bookTasks.get(runningLine) instanceof JnpcTask.Expedition
				? ExpeditionPlaces.workLeft(player, runningLine) : Long.MAX_VALUE;

		// Etapa 7: a sessão de uma viagem para casa começa na partida. Os primeiros travelTicks são a
		// viagem: gasta a fome de andar e não conta como trabalho da linha do livro.
		long travelTicks = Math.max(0L, record.travel().ticks());
		// Risco da viagem (decisão do usuário): os primeiros far.travel_safe_minutes são seguros; numa
		// viagem curta, ela toda. Nenhuma luta é sorteada antes de noFightEnd.
		long safeTicks = (long) (ImStillHereConfig.FAR_TRAVEL_SAFE_MINUTES.get() * TICKS_PER_MINUTE);
		long noFightEnd = travelTicks <= safeTicks ? travelTicks : safeTicks;

		List<Food> foods = edibleFoods(player);
		Map<Integer, Integer> eaten = new LinkedHashMap<>();
		End end = End.NONE;
		long t = 0L;
		long taskTicks = 0L;

		// Sem tarefa nenhuma (ou só "seguir"), sem "sem comida" e fora do modo bolsa cheia, o JNPC ao vivo
		// fica parado e "dormindo" (JnpcPlayer.isAwake): nem a fome nem a regeneração rodam. Longe, igual.
		// A viagem para casa (etapa 7) não é "parado": ele está andando.
		boolean idle = taskRate < 0.0 && starvingTicks < 0.0 && fullBagTicks < 0.0 && record.travel().ticks() <= 0L;

		// Lutas esperadas (etapa 4). O JNPC parado e "dormindo" também não luta (decisão a nivelar).
		FarCombat.Plan fights = idle ? null : FarCombat.plan(player, record, clockAtStart);
		// Fase 6, evento 1: bônus do Pedido de Socorro (até 20%): cada luta longe tira menos vida pelo resto
		// da sessão. 0 = sem bônus. Gravado por sessão em EventSavedData (ver EventRules).
		double damageFactor = 1.0 - dev.imstillhere.event.EventRules.state(player.level().getServer(), record).farDamageReduction();
		FarCombat.Tally tally = new FarCombat.Tally();
		// nextFight(t) sorteia uma luta DEPOIS de t: partir de noFightEnd - 1 pula a parte segura da viagem.
		long nextFight = fights == null ? Long.MAX_VALUE : fights.nextFight(Math.max(0L, noFightEnd - 1L));

		// Fase 5, etapa 5: a sessão acaba de vez em balance.inactivity_hours (contadas desde o logout, com
		// o servidor ligado). O cálculo não passa desse ponto. t = 0 é o começo desta sessão longe (farSince).
		long inactivityAt = WorkPace.ticksUntilInactivity(WorkPace.sessionTicks(player, record.farSince()));

		// Fase 6, evento 4: o acampamento. null = nesta sessão longe não pode haver (sem permissão, fora da
		// expedição no lugar, ou numa dimensão sem dia e noite). Ver CampEvent.
		// Fase 6, fechamento: as vagas do teto de eventos que sobram nesta sessão do JNPC, divididas entre o
		// acampamento e a Ajuda do golem (o primeiro a acontecer no tempo da conta pega a vaga). Ver EventSlots.
		dev.imstillhere.event.EventSlots slots = new dev.imstillhere.event.EventSlots(
				dev.imstillhere.event.EventRules.slotsForSimulation(player.level().getServer(), record));
		dev.imstillhere.event.CampEvent.Planner camp = idle ? null
				: dev.imstillhere.event.CampEvent.planner(player, record, clockAtStart, workLimit != Long.MAX_VALUE, slots);
		// Fase 6, evento 5: a tempestade gravada desta sessão longe (null = nenhuma). Ver MishapEvents.
		dev.imstillhere.event.MishapEvents.StormPlan storm = idle ? null
				: dev.imstillhere.event.MishapEvents.stormPlan(player.level().getServer(), record);
		// Fase 6, evento 8: a Ajuda do golem (null = nesta sessão longe não pode haver: sem permissão ou sem
		// vila perto do trabalho). Ver GolemHelpEvent.
		dev.imstillhere.event.GolemHelpEvent.Planner golem = idle ? null
				: dev.imstillhere.event.GolemHelpEvent.planner(player, record, slots);
		double campHealCost = ImStillHereConfig.EVENTS_CAMP_HEAL_COST_FACTOR.get();
		int campHealInterval = ImStillHereConfig.EVENTS_CAMP_HEAL_INTERVAL_TICKS.get();
		long limit = Math.min(ticks, inactivityAt);

		while (!idle && t < limit) {
			long left = limit - t;
			boolean hurt = health < maxHealth;

			// 1. Comer (só com comida; "sem comida" é para sempre, mesmo se aparecesse comida).
			if (starvingTicks < 0.0) {
				Food next;
				while ((next = cheapest(foods)) != null) {
					boolean fits = next.nutrition <= FoodConstants.MAX_FOOD - food;
					boolean needsToHeal = hurt && food < FoodConstants.HEAL_LEVEL;
					if (!fits && !needsToHeal) {
						break;
					}
					// Mesma conta de FoodData.eat(FoodProperties): fome até 20; saturação até a fome.
					food = Math.min(FoodConstants.MAX_FOOD, food + next.nutrition);
					saturation = Math.max(0.0F, Math.min(saturation + next.saturation, food));
					next.count--;
					eaten.merge(next.slot, 1, Integer::sum);
					if (camp != null && camp.camping(t)) {
						camp.addEaten(); // comida comida no acampamento (para o Diário)
					}
				}
				// 2. Acabou a comida? (mesma regra do JnpcHunger)
				if (cheapest(foods) == null && food <= starvingLevel) {
					starvingTicks = 0.0;
				}
			}

			// 3. Hora de uma luta: perde a vida da luta e ganha o cansaço dos golpes. Depois volta ao
			// começo do laço, para comer se a luta deixou o JNPC ferido e com fome baixa.
			if (t >= nextFight) {
				// Fase 6, evento 4: no acampamento, só parte das lutas sorteadas acontece (as outras são puladas).
				if (camp != null && camp.camping(t) && !camp.keepsFight()) {
					nextFight = fights.nextFight(t);
					continue;
				}
				// Fase 6, evento 5: abrigado da tempestade, também só parte das lutas acontece. Mesma condição do
				// trecho de trabalho abaixo (fora da viagem, do modo bolsa cheia e do acampamento).
				boolean inStorm = storm != null && storm.inWindow(t) && t >= travelTicks && fullBagTicks < 0.0 && starvingTicks < 0.0
						&& (camp == null || !camp.camping(t));
				if (inStorm && !storm.keepsFight(t)) {
					nextFight = fights.nextFight(t);
					continue;
				}
				FarCombat.Fight fight = fights.fight(t, tally);
				// Fase 6, evento 8: perto de uma vila, um golem pode entrar nesta luta (menos dano). Só no ponto de
				// trabalho (depois da viagem) e nunca contra dragão; o planejador sorteia e guarda a luta.
				double golemFactor = golem == null || t < travelTicks || fights.lastFightWasDragon() ? 1.0
						: golem.onFight(t, fight.foe().id(), (float) (fight.damage() * damageFactor));
				health -= (float) (fight.damage() * damageFactor * golemFactor);
				exhaustion = Math.min(MAX_EXHAUSTION, exhaustion + fight.foe().exhaustion());
				float[] drained = drain(exhaustion, saturation, food, floor, peaceful);
				exhaustion = drained[0];
				saturation = drained[1];
				food = (int) drained[2];
				if (health <= 0.0F) {
					// A morte de verdade (punição) é aplicada por quem chamou; aqui o cálculo só para.
					health = 1.0F;
					tally.killer = fight.foe().id();
					// Morreu nesta luta: o monstro não foi derrotado (sem despojos nem XP dele).
					tally.loseLastFight();
					if (golem != null) {
						golem.onDeath(t); // morreu na luta com o golem: a ajuda não conta (nem gasta o limite)
					}
					end = End.DEATH;
					break;
				}
				nextFight = fights.nextFight(t);
				continue;
			}

			// 3a. "Sem comida": só os relógios andam (a fome está no piso; a vida não volta abaixo de 18).
			if (starvingTicks >= 0.0) {
				if (starvingTicks >= starvingEnd) {
					end = End.STARVATION;
					break;
				}
				boolean patrolling = starvingTicks < starvingPatrolEnd;
				double boundary = patrolling ? starvingPatrolEnd : starvingEnd;
				long dt = Math.max(1L, Math.min(Math.min(left, nextFight - t), (long) Math.ceil(boundary - starvingTicks)));
				if (patrolling) {
					// Cansaço da patrulha: gasta a saturação que sobrou (a fome não desce do piso).
					exhaustion += (float) (walkRate * dt);
					float[] drained = drain(exhaustion, saturation, food, floor, peaceful);
					exhaustion = drained[0];
					saturation = drained[1];
					food = (int) drained[2];
				}
				starvingTicks += dt;
				t += dt;
				continue;
			}

			// 3b. Com comida: a viagem para casa (etapa 7), a atividade da linha do livro, ou andar no
			// modo bolsa cheia. Na viagem os relógios da bolsa cheia não andam (ele está a caminho).
			boolean traveling = t < travelTicks;
			if (!traveling && taskRate < 0.0 && fullBagTicks < 0.0) {
				break; // chegou e não tem tarefa: na base ele fica parado e "dormindo" (ver idle acima)
			}
			boolean fullBag = !traveling && fullBagTicks >= 0.0;
			if (fullBag && fullBagTicks >= fullBagEnd) {
				end = End.FULL_BAG;
				break;
			}
			if (!traveling && !fullBag && taskTicks >= workLimit) {
				end = End.EXPEDITION_DONE;
				break;
			}
			// Fase 6, evento 4: o acampamento só começa trabalhando no lugar (fora da viagem e do modo bolsa
			// cheia). tryStart sorteia a noite quando ela começa; camping diz se este trecho é de descanso.
			boolean campEligible = camp != null && !traveling && !fullBag;
			// Fase 6, evento 5: na janela da tempestade (e fora de um acampamento já começado), o JNPC está abrigado.
			boolean storming = storm != null && !traveling && !fullBag && storm.inWindow(t) && (camp == null || !camp.camping(t));
			if (campEligible && !storming) {
				// O sorteio da noite do acampamento espera a tempestade acabar (a noite ainda não sorteada é
				// sorteada no primeiro trecho depois dela).
				camp.tryStart(t, cheapest(foods) != null);
			}
			boolean camping = campEligible && camp.camping(t);
			// Acampado ou abrigado da tempestade, o JNPC está parado: não gasta a fome da atividade (acampado,
			// só a da cura, abaixo).
			double rate = camping || storming ? 0.0 : traveling || fullBag ? walkRate : Math.max(0.0, taskRate);
			long dt = traveling ? Math.min(left, travelTicks - t) : left;
			if (rate > 0.0) {
				dt = Math.min(dt, (long) Math.ceil(Math.max(0.0F, EXHAUSTION_DROP - exhaustion) / rate) + 1L);
			}
			int regenInterval = 0;
			if (camping && hurt) {
				// Acampamento: a cura vale com qualquer fome acima do piso (a fome de verdade paga a cura) e com a
				// regeneração natural desligada. Com fome cheia e saturação, a rápida do jogo; senão, a do acampamento.
				if (saturation > 0.0F && food >= FoodConstants.MAX_FOOD) {
					regenInterval = FAST_REGEN_TICKS;
				} else if (food > floor || saturation > 0.0F) {
					regenInterval = campHealInterval;
				}
			} else if (naturalRegen && hurt) {
				if (saturation > 0.0F && food >= FoodConstants.MAX_FOOD) {
					regenInterval = FAST_REGEN_TICKS;
				} else if (food >= FoodConstants.HEAL_LEVEL) {
					regenInterval = SLOW_REGEN_TICKS;
				}
			}
			if (regenInterval > 0) {
				dt = Math.min(dt, Math.max(1, regenInterval - tickTimer));
			}
			if (fullBag) {
				dt = Math.min(dt, (long) Math.ceil(fullBagEnd - fullBagTicks));
			}
			dt = Math.min(dt, nextFight - t);
			if (campEligible && !storming) {
				dt = Math.min(dt, camp.untilChange(t)); // não pular o anoitecer nem o fim do acampamento
			}
			if (storm != null && !traveling && !fullBag && !camping) {
				dt = Math.min(dt, storm.untilChange(t)); // não pular o começo nem o fim da tempestade
			}
			if (!traveling && !fullBag && !camping && !storming && workLimit != Long.MAX_VALUE) {
				dt = Math.min(dt, workLimit - taskTicks); // para exatamente no fim do trabalho da expedição
			}
			dt = Math.max(1L, dt);

			// 4. Avança até o acontecimento e o aplica.
			exhaustion = Math.min(MAX_EXHAUSTION, exhaustion + (float) (rate * dt));
			tickTimer = regenInterval > 0 ? tickTimer + (int) Math.min(dt, Integer.MAX_VALUE) : 0;
			if (traveling) {
				// viagem: só a fome de andar, nada rende
			} else if (camping) {
				// acampamento: descanso, nada rende (a expedição termina mais tarde)
			} else if (storming) {
				storm.sheltered(t, dt); // tempestade: abrigado, nada rende (a expedição termina mais tarde)
			} else if (fullBag) {
				fullBagTicks += dt;
			} else if (rate > 0.0) {
				taskTicks += dt; // fazendo a linha do livro (rende no FarWork)
			}
			t += dt;
			if (regenInterval > 0 && tickTimer >= regenInterval) {
				// No acampamento, cada ponto de vida custa só uma fração do cansaço do jogo (padrão: metade).
				float costFactor = camping ? (float) campHealCost : 1.0F;
				float before = health;
				if (regenInterval == FAST_REGEN_TICKS) {
					float spent = Math.min(saturation, 6.0F);
					health = Math.min(maxHealth, health + spent / 6.0F);
					exhaustion = Math.min(MAX_EXHAUSTION, exhaustion + spent * costFactor);
				} else {
					health = Math.min(maxHealth, health + 1.0F);
					exhaustion = Math.min(MAX_EXHAUSTION, exhaustion + SLOW_REGEN_EXHAUSTION * costFactor);
				}
				if (camping) {
					camp.addHealed(health - before);
				}
				tickTimer = 0;
			}
			float[] drained = drain(exhaustion, saturation, food, floor, peaceful);
			exhaustion = drained[0];
			saturation = drained[1];
			food = (int) drained[2];
		}

		// O trabalho da expedição chegou ao limite exatamente no último instante da conta: o laço saiu (t chegou
		// ao tempo pedido) antes da volta que marca o fim. Acontece quando o JNPC volta exatamente no tick do fim
		// previsto (a volta é conferida a cada 20 ticks). Sem isto, a expedição ficava com o trabalho todo feito
		// mas "em andamento", e o JNPC saía para longe sem fim previsto, preso como dados (achado no teste do
		// evento 5, 2026-12-10).
		if (end == End.NONE && workLimit != Long.MAX_VALUE && taskTicks >= workLimit) {
			end = End.EXPEDITION_DONE;
		}
		// Sessão viva até o fim do tempo pedido, mas a inatividade cai dentro dele: acaba ali. Vale também
		// para o JNPC parado ("dormindo") ou já sem tarefa, que não saem do laço com outro fim.
		if (end == End.NONE && inactivityAt <= ticks) {
			end = End.INACTIVITY;
			t = Math.max(t, inactivityAt);
		}
		long simulated = Math.min(t, ticks);
		return new Result(simulated, food, saturation, exhaustion, tickTimer, health, starvingTicks, fullBagTicks, eaten,
				tally.summary(fights), taskTicks, end, camp == null ? null : camp.summary(simulated),
				storm == null ? null : storm.summary(), golem == null ? null : golem.summary(simulated));
	}

	/**
	 * Gasta o cansaço acumulado: cada 4,0 tira 1 de saturação ou, sem saturação, 1 de fome (nunca
	 * abaixo do piso; nunca no Pacífico). Conta em lote, porque no "sem comida" o pulo pode ser longo.
	 *
	 * @param exhaustion cansaço acumulado
	 * @param saturation saturação atual
	 * @param food       fome atual
	 * @param floor      piso da fome
	 * @param peaceful   dificuldade Pacífica
	 * @return {cansaço que sobrou, saturação nova, fome nova}
	 */
	private static float[] drain(float exhaustion, float saturation, int food, int floor, boolean peaceful) {
		int points = (int) Math.floor(exhaustion / EXHAUSTION_DROP);
		if (points <= 0) {
			return new float[]{exhaustion, saturation, food};
		}
		exhaustion -= points * EXHAUSTION_DROP;
		// Saturação primeiro: cada ponto tira 1 (a última fração vai inteira, como no jogo).
		int fromSaturation = Math.min(points, (int) Math.ceil(saturation));
		saturation = Math.max(0.0F, saturation - fromSaturation);
		points -= fromSaturation;
		if (points > 0 && !peaceful && food > floor) {
			food = Math.max(floor, food - points);
		}
		return new float[]{exhaustion, saturation, food};
	}

	/**
	 * Cansaço por tick para um custo da config ("minutos para gastar 1 ponto").
	 *
	 * @param minutesPerPoint minutos por ponto
	 * @return cansaço por tick
	 */
	private static double rate(double minutesPerPoint) {
		return EXHAUSTION_DROP / (minutesPerPoint * TICKS_PER_MINUTE);
	}

	/**
	 * Cansaço por tick da linha do livro que o JNPC fazia. "Seguir" é pulado (o alvo é um jogador, que
	 * não está perto: ao vivo a linha também seria pulada); vale a próxima linha.
	 *
	 * @param tasks as tarefas do livro
	 * @param index a linha atual
	 * @return cansaço por tick, ou -1 se não sobra tarefa (o JNPC fica parado)
	 */
	private static double taskRate(List<JnpcTask> tasks, int index) {
		for (int i = Math.max(0, index); i < tasks.size(); i++) {
			JnpcTask task = tasks.get(i);
			if (task instanceof JnpcTask.Gather || task instanceof JnpcTask.Expedition) {
				// A expedição trabalha (minera, corta, caça) como o minerar/coletar.
				return rate(ImStillHereConfig.HUNGER_WORK_COST.get());
			}
			if (task instanceof JnpcTask.Patrol) {
				return rate(ImStillHereConfig.HUNGER_WALK_COST.get());
			}
			if (task instanceof JnpcTask.Hunt) {
				// Na tarefa "caçar" o JNPC passa quase todo o tempo esperando o intervalo da caça.
				return rate(ImStillHereConfig.HUNGER_HUNT_WAIT_COST.get());
			}
		}
		return -1.0;
	}

	/**
	 * A linha do livro que o JNPC faz longe: a primeira, a partir da atual, que não é "seguir" (a mesma
	 * regra do {@link #taskRate}).
	 *
	 * @param tasks as tarefas do livro
	 * @param index a linha atual
	 * @return o número da linha, ou -1 se não sobra tarefa
	 */
	private static int runningLine(List<JnpcTask> tasks, int index) {
		for (int i = Math.max(0, index); i < tasks.size(); i++) {
			if (!(tasks.get(i) instanceof JnpcTask.Follow)) {
				return i;
			}
		}
		return -1;
	}

	/**
	 * Copia as comidas aceitas do inventário (mesma regra do JnpcHunger.isEdible) e, depois, as de
	 * dentro das mochilas (ContainerFood, opção B da Fase 5).
	 *
	 * @param player o jogador
	 * @return as comidas, uma por espaço
	 */
	private static List<Food> edibleFoods(ServerPlayer player) {
		Inventory inventory = player.getInventory();
		List<Food> foods = new ArrayList<>();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (JnpcHunger.isEdible(stack)) {
				foods.add(new Food(slot, stack.get(DataComponents.FOOD), stack.getCount()));
			}
		}
		for (ContainerFood.Entry entry : ContainerFood.list(player)) {
			if (entry.index() < CONTAINER_KEY_STRIDE) {
				foods.add(new Food(CONTAINER_KEY_BASE + entry.inventorySlot() * CONTAINER_KEY_STRIDE + entry.index(), entry.food(),
						entry.amount()));
			}
		}
		return foods;
	}

	/**
	 * A comida que enche MENOS e ainda tem unidade na conta (empate: o primeiro espaço, como no
	 * JnpcHunger).
	 *
	 * @param foods as comidas
	 * @return a comida, ou {@code null} se acabou tudo
	 */
	private static Food cheapest(List<Food> foods) {
		Food best = null;
		for (Food food : foods) {
			if (food.count <= 0) {
				continue;
			}
			// A comida solta vem antes da de mochila (como no JnpcHunger); entre iguais, a que enche menos.
			if (best == null || (best.packed && !food.packed) || (best.packed == food.packed && food.nutrition < best.nutrition)) {
				best = food;
			}
		}
		return best;
	}

	// ------------------------------------------------------------------------------------------
	// Previsão e aplicação
	// ------------------------------------------------------------------------------------------

	/**
	 * Prevê quando a sessão longe acabaria (fome, bolsa cheia ou vida no fim numa luta), a partir do
	 * estado atual. As lutas sorteiam com a semente da sessão: o cálculo de verdade, ao voltar, sorteia
	 * as mesmas.
	 *
	 * @param player o JNPC (ainda no mundo, logo antes de sair)
	 * @param record a ficha atual
	 * @param start  relógio do mundo em que a sessão longe começa
	 * @return relógio do mundo do fim previsto, ou 0 se não acaba em {@link #MAX_PREDICTION_TICKS}
	 */
	public static long predictEnd(ServerPlayer player, JnpcRecord record, long start) {
		// Fase 6, evento 5: anota se o lugar desta sessão longe pode ter tempestade (e leva o resto de uma
		// tempestade já começada na mesma sessão). ANTES do simulate: a conta lê a janela gravada.
		dev.imstillhere.event.MishapEvents.rememberStormPlace(player.level().getServer(), player, record, start);
		// Fase 6, evento 8: decide e grava se pode haver Ajuda do golem nesta sessão longe e qual vila fica perto
		// do trabalho. ANTES do simulate (a conta lê o que ficou gravado) e com o JNPC ainda no mundo (a vila de
		// verdade da base só pode ser olhada com a área carregada).
		dev.imstillhere.event.GolemHelpEvent.rememberGate(player.level().getServer(), player, record);
		Result result = simulate(player, record, MAX_PREDICTION_TICKS, player.level().getDayTime());
		// Fase 6, evento 4: grava a permissão do acampamento desta sessão longe (o cálculo de verdade, na volta,
		// usa a mesma) e a janela prevista (para o radar dizer "acampando" com o JNPC em dados).
		dev.imstillhere.event.CampEvent.rememberPrediction(player.level().getServer(), record, start, result.camp());
		// Fase 6, fechamento: a ajuda prevista reserva a vaga dela no teto de eventos (ver EventSlots): a
		// tempestade e o Pedido de Socorro que nascerem com o JNPC longe contam a reserva.
		dev.imstillhere.event.GolemHelpEvent.rememberPrediction(player.level().getServer(), record, result.golem());
		return result.end() == End.NONE ? 0L : start + result.simulatedTicks();
	}

	/**
	 * Aplica a um jogador (o JNPC que acabou de nascer ou o jogador que entrou) o tempo passado na sessão
	 * longe da ficha: tira do inventário a comida comida e acerta fome, saturação, cansaço e vida.
	 *
	 * <p>ANTI-DUPLICAÇÃO: a sessão aplicada é marcada no attachment FAR_CLOCK_APPLIED, gravado no mesmo
	 * .dat do inventário. Se a mesma sessão já foi aplicada (ex.: o .dat foi gravado mas a ficha não,
	 * antes de um crash), não faz nada.
	 *
	 * @param player    quem recebe o resultado
	 * @param farRecord a ficha da sessão longe (com farPos e farSince)
	 * @param now       relógio do mundo agora (getGameTime do Overworld)
	 * @return o resultado, ou vazio se não havia o que aplicar
	 */
	public static Optional<Result> catchUp(ServerPlayer player, JnpcRecord farRecord, long now) {
		if (farRecord.farPos().isEmpty()) {
			return Optional.empty();
		}
		long session = farRecord.farSince();
		if (player.getData(ModAttachments.FAR_CLOCK_APPLIED) == session) {
			ImStillHere.LOGGER.info("Far session {} of {} was already applied; skipping", session, player.getScoreboardName());
			return Optional.empty();
		}
		long elapsed = Math.max(0L, now - session);
		// Relógio do dia no começo da sessão: o de agora menos o tempo passado (se o dia anda).
		long clockNow = player.level().getDayTime();
		long clockAtStart = player.level().getGameRules().getBoolean(GameRules.RULE_DAYLIGHT) ? clockNow - elapsed : clockNow;
		Result result = simulate(player, farRecord, elapsed, clockAtStart);
		// Fase 6, fechamento: as reservas de vaga do teto (ver EventSlots) passam a ser as da conta de verdade.
		// ANTES do Achado e da Escavação, logo abaixo: eles olham o teto, e um acampamento ou uma ajuda que a
		// previsão esperava, mas que não aconteceu (ex.: o jogador entrou antes da noite), não pode tirar a vaga
		// deles. Os onApplied de cada evento, mais abaixo, contam o evento e apagam a reserva.
		dev.imstillhere.event.CampEvent.rememberPrediction(player.level().getServer(), farRecord, session, result.camp());
		dev.imstillhere.event.GolemHelpEvent.rememberPrediction(player.level().getServer(), farRecord, result.golem());
		apply(player, result);
		// As idas ao baú por causa dos drops das lutas (Fase 5, etapa 2) saem do tempo de trabalho.
		long fightTrips = FarCombat.apply(player, result.fights(), farRecord);
		// Rendimento da tarefa (etapa 6): valor esperado dos blocos anotados ao sair do mundo.
		long workTicks = Math.max(0L, result.taskTicks() - fightTrips);
		FarWork.Summary work = FarWork.apply(player, farRecord, workTicks);
		// Fase 6, evento 6: o Achado de exploração (uma pilha do baú de uma estrutura conhecida perto do
		// trabalho). DEPOIS do rendimento, com o mesmo tempo de trabalho; ANTES da marca abaixo, como o
		// FarWork: tudo que entra na bolsa nesta sessão longe fica no mesmo .dat da marca.
		dev.imstillhere.event.ExplorationFind.tryFind(player, farRecord, workTicks);
		// Fase 6, evento 7: a Escavação (blocos suspeitos de uma estrutura conhecida perto do trabalho, com o
		// pincel do JNPC). Mesmo lugar e mesma razão do Achado: depois do rendimento, antes da marca.
		dev.imstillhere.event.ExcavationEvent.tryExcavate(player, farRecord, workTicks);
		player.setData(ModAttachments.FAR_CLOCK_APPLIED, session);
		// Fase 6, evento 4: o acampamento (se houve) vira evento contado, registro do Diário e linha do radar.
		dev.imstillhere.event.CampEvent.onApplied(player, farRecord, result.camp());
		// Fase 6, evento 5: a tempestade (se o JNPC ficou abrigado) vira registro do Diário e linha do radar.
		dev.imstillhere.event.MishapEvents.onStormApplied(player, farRecord, result.storm());
		// Fase 6, evento 8: a Ajuda do golem (se houve) vira evento contado, registro do Diário e linha do radar.
		dev.imstillhere.event.GolemHelpEvent.onApplied(player, farRecord, result.golem());
		// Diário de Expedição (Fase 6, evento 2): o tempo como "só dados", a comida comida e as lutas. Depois
		// da marca acima, no mesmo .dat: uma sessão longe aplicada duas vezes seria contada duas vezes, mas a
		// marca impede a segunda aplicação (o "return" lá em cima).
		dev.imstillhere.journal.JournalRecorder.onFarSession(player, elapsed, result.fights().fights(), result.fights().kills());
		dev.imstillhere.journal.JournalRecorder.onFoodEaten(player, result.totalEaten());
		ImStillHere.LOGGER.info("Far clock of {}: {} min away, ate {} item(s) {}, hunger {}, saturation {}, health {}{}{}",
				player.getScoreboardName(), elapsed / 1200L, result.totalEaten(), result.eaten(), result.food(),
				String.format(java.util.Locale.ROOT, "%.1f", result.saturation()),
				String.format(java.util.Locale.ROOT, "%.1f", result.health()),
				result.starvingTicks() >= 0.0 ? ", out of food for " + (long) (result.starvingTicks() / TICKS_PER_MINUTE) + " min" : "",
				result.end() == End.NONE ? "" : ", session ended: " + result.end());
		if (result.fights().fights() > 0) {
			ImStillHere.LOGGER.info("Far fights of {}: {}", player.getScoreboardName(), result.fights().describe());
		}
		// Log do radar (ActivityLog): o resumo da sessão longe numa linha (o que aconteceu enquanto o JNPC
		// era só dados). A chave leva a sessão, para duas sessões seguidas nunca se juntarem.
		ActivityLog.add(player.getUUID(), "far:" + session, String.format(java.util.Locale.ROOT,
				"longe por %d min: comeu %d, %d luta(s), %d item(ns) na bolsa%s", elapsed / 1200L, result.totalEaten(),
				result.fights().fights(), work == null ? 0 : work.items(), result.end() == End.NONE ? "" : " (fim: " + endText(result.end()) + ")"));
		return Optional.of(result);
	}

	/**
	 * Muda o jogador conforme o resultado. Cada unidade comida sai da pilha (com o recipiente que a
	 * comida deixa, como a tigela do ensopado: no mesmo espaço se a pilha acabou, senão no inventário
	 * ou, sem espaço, no chão aos pés dele).
	 *
	 * @param player o jogador
	 * @param result o resultado do cálculo
	 */
	private static void apply(ServerPlayer player, Result result) {
		Inventory inventory = player.getInventory();
		for (Map.Entry<Integer, Integer> entry : result.eaten().entrySet()) {
			int slot = entry.getKey();
			if (slot >= CONTAINER_KEY_BASE) {
				applyPacked(player, slot, entry.getValue());
				continue;
			}
			for (int i = 0; i < entry.getValue(); i++) {
				ItemStack stack = inventory.getItem(slot);
				if (stack.isEmpty()) {
					break; // não deveria acontecer: o cálculo partiu deste mesmo inventário
				}
				// O que sobra ao comer (a tigela da sopa...). 1.21.1: vem do próprio FOOD (usingConvertsTo);
				// a 26.1.2 tinha o componente USE_REMAINDER. Lido ANTES do shrink, que pode esvaziar a pilha.
				ItemStack remainder = remainderOf(stack);
				stack.shrink(1);
				if (!remainder.isEmpty()) {
					ItemStack leftover = remainder;
					if (stack.isEmpty()) {
						inventory.setItem(slot, leftover);
					} else if (!inventory.add(leftover)) {
						player.drop(leftover, false);
					}
				}
			}
		}
		FoodData foodData = player.getFoodData();
		foodData.setFoodLevel(result.food());
		foodData.setSaturation(result.saturation());
		foodData.exhaustionLevel = result.exhaustion();
		foodData.tickTimer = result.tickTimer();
		player.setHealth(result.health());
	}

	/**
	 * Tira de uma mochila as unidades comidas na conta longe (opção B da Fase 5). O recipiente que a
	 * comida deixa vai para o inventário ou, sem espaço, para o chão aos pés do jogador.
	 *
	 * <p>ARMADILHA: a conta partiu deste mesmo inventário, mas, se a mochila mudou no meio (não deveria),
	 * só sai o que ainda existe: nunca duplica nem tira de outro lugar.
	 *
	 * @param player o jogador
	 * @param key    a chave da comida (ver CONTAINER_KEY_BASE)
	 * @param count  quantas unidades foram comidas
	 */
	private static void applyPacked(ServerPlayer player, int key, int count) {
		int inventorySlot = (key - CONTAINER_KEY_BASE) / CONTAINER_KEY_STRIDE;
		int index = (key - CONTAINER_KEY_BASE) % CONTAINER_KEY_STRIDE;
		for (ContainerFood.Entry entry : ContainerFood.list(player)) {
			if (entry.inventorySlot() != inventorySlot || entry.index() != index) {
				continue;
			}
			for (int i = 0; i < count; i++) {
				ItemStack one = ContainerFood.takeOne(player, inventorySlot, index, entry.resource());
				if (one.isEmpty()) {
					return;
				}
				ItemStack remainder = remainderOf(one);
				if (!remainder.isEmpty()) {
					ItemStack leftover = remainder;
					if (!player.getInventory().add(leftover)) {
						player.drop(leftover, false);
					}
				}
			}
			return;
		}
	}

	/**
	 * Texto curto, em português, de como acabou uma sessão longe (para o log do radar).
	 *
	 * @param end o fim
	 * @return o texto
	 */
	private static String endText(End end) {
		return switch (end) {
			case NONE -> "nenhum";
			case STARVATION -> "sem comida";
			case FULL_BAG -> "bolsa cheia sem onde guardar";
			case INACTIVITY -> "tempo máximo de atividade";
			case EXPEDITION_DONE -> "trabalho da expedição acabou";
			case DEATH -> "morreu numa luta";
		};
	}

	/**
	 * O que sobra depois de comer uma unidade de um item (a tigela da sopa, por exemplo), como item novo.
	 *
	 * <p>Port para a 1.21.1: a sobra vem do componente FOOD (campo usingConvertsTo). A 26.1.2 tinha um
	 * componente próprio para isso (USE_REMAINDER), que não existe na 1.21.1.
	 *
	 * @param stack a comida
	 * @return uma cópia da sobra, ou {@link ItemStack#EMPTY} se não sobra nada
	 */
	private static ItemStack remainderOf(ItemStack stack) {
		net.minecraft.world.food.FoodProperties food = stack.get(DataComponents.FOOD);
		return food == null ? ItemStack.EMPTY : food.usingConvertsTo().map(ItemStack::copy).orElse(ItemStack.EMPTY);
	}
}
