/*
 * GolemHelpEvent.java: a Ajuda do golem (Fase 6, evento 8).
 *
 * A IDEIA (decisões do usuário, 2026-12-11; PROXIMOS_PASSOS.md, evento 8): longe, trabalhando perto de uma
 * vila, o JNPC entra numa briga e um golem de ferro da vila vem ajudar: naquela luta ele toma menos dano
 * (events.golem_help_damage_multiplier, padrão 0,5 = metade). O mod NÃO usa um golem de verdade (longe, a
 * área nem está carregada): ele supõe que a vila tem um, mesmo que ela esteja destruída.
 *
 * O QUE CONTA COMO "PERTO DE UMA VILA":
 *  - uma estrutura conhecida (catálogo do mundo ou lista do jogador, a mesma busca dos eventos 6 e 7) da
 *    tag im_still_here:jnpc_golem_villages (padrão: #minecraft:village; vilas de outros mods entram pelo
 *    datapack), a até events.golem_help_radius blocos (96) do ponto de trabalho. A vila da própria
 *    expedição também vale;
 *  - nas tarefas na base (fora da expedição), também a vila "de verdade" para o jogo
 *    (ServerLevel.isVillage: camas, sino ou locais de trabalho ocupados por aldeões), olhada na saída para
 *    longe, quando a área ainda está carregada. Pega uma base com aldeões ou uma farm de golem.
 *
 * QUANDO: em qualquer luta longe no ponto de trabalho (fora da viagem e da ida ao Baú de Expedição), nunca
 * contra dragões. Cada luta perto da vila tem events.golem_help_chance (10%); o golem ajuda em UMA luta por
 * sessão. As regras comuns (teto de eventos, 1 por sessão, cooldown events.golem_help_cooldown_hours) valem
 * pela EventRules.
 *
 * COMO A CONTA FUNCIONA: a ajuda acontece DENTRO do relógio longe (FarClock.simulate), porque muda a vida e,
 * com ela, a comida e o fim da sessão. A permissão e a vila são decididas na saída para longe e gravadas
 * (GolemGate, no events.dat); o sorteio de cada luta usa uma semente própria, tirada da semente da sessão
 * longe. Assim a previsão do fim (na saída) e o cálculo de verdade (na volta) dão o mesmo resultado, e as
 * outras lutas da sessão continuam as mesmas, com ou sem o evento.
 *
 * CONEXÕES: FarClock (predictEnd chama rememberGate antes da conta; simulate usa o Planner; catchUp chama
 * onApplied), EventRules (regras comuns e registro para o Diário), EventSavedData (GolemGate),
 * ExplorationFind (busca das estruturas conhecidas e ponto de trabalho) e o comando de teste
 * /ish debug event 8.
 */
package dev.imstillhere.event;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.EventSavedData;
import dev.imstillhere.data.ExpeditionPlace;
import dev.imstillhere.data.ExpeditionState;
import dev.imstillhere.data.GolemGate;
import dev.imstillhere.data.JnpcRecord;
import dev.imstillhere.data.ModAttachments;
import dev.imstillhere.jnpc.ActivityLog;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.levelgen.structure.Structure;

/**
 * A Ajuda do golem. Só métodos estáticos (e, na conta longe, o planejador).
 */
public final class GolemHelpEvent {

	/** Id do evento (tabela da Fase 6 no PROXIMOS_PASSOS.md); chave do contador, do cooldown e do registro. */
	public static final String EVENT_ID = "golem_help";

	/**
	 * TAG de estruturas que contam como vila com golem
	 * (data/im_still_here/tags/worldgen/structure/jnpc_golem_villages.json). Uma TAG é uma lista com nome,
	 * editável por datapack sem recompilar o mod; o padrão inclui a tag do jogo #minecraft:village (as cinco
	 * vilas comuns). Um mod de vilas que não põe as dele em #minecraft:village pode ser somado aqui.
	 */
	public static final TagKey<Structure> VILLAGES = TagKey.create(Registries.STRUCTURE,
			ResourceLocation.fromNamespaceAndPath(ImStillHere.MOD_ID, "jnpc_golem_villages"));

	/**
	 * "Sal" da semente da Ajuda do golem: um número qualquer misturado à semente da sessão longe, para este
	 * sorteio não repetir o das lutas (FarCombat), do acampamento e dos outros eventos, que partem da mesma
	 * semente.
	 */
	private static final long SEED_SALT = 0x474F4C454DL; // "GOLEM" em ASCII

	/**
	 * O resultado da última ajuda forçada pelo comando de teste, por JNPC (texto para o comando mostrar quando
	 * usado de novo). Só na memória: some ao reiniciar o servidor (é uma ferramenta de teste).
	 */
	private static final Map<UUID, String> LAST_FORCED_RESULT = new ConcurrentHashMap<>();

	/** Só métodos estáticos: ninguém cria um GolemHelpEvent. */
	private GolemHelpEvent() {
	}

	// ------------------------------------------------------------------------------------------
	// Permissão e vila da sessão longe
	// ------------------------------------------------------------------------------------------

	/**
	 * A permissão da sessão longe da ficha. Se já está gravada (mesmo farSince), devolve a gravada; senão,
	 * decide agora: as regras comuns com o relógio do COMEÇO da sessão longe (farSince), para o cooldown dar a
	 * mesma resposta em qualquer hora, e a vila perto do trabalho. Não grava nada (quem grava é
	 * {@link #rememberGate}).
	 *
	 * <p>Quando a gravada falta na volta (não deveria: toda saída para longe passa pelo FarClock.predictEnd),
	 * a vila "de verdade" só é olhada se a área estiver carregada; senão, só as estruturas conhecidas valem.
	 *
	 * @param server o servidor
	 * @param player o jogador da conta (o JNPC ou o jogador no login): dá a expedição e a lista de lugares
	 * @param record a ficha do JNPC (com farSince e farPos)
	 * @return a permissão
	 */
	public static GolemGate gate(MinecraftServer server, ServerPlayer player, JnpcRecord record) {
		Optional<GolemGate> stored = EventSavedData.get(server).golem(record.uuid());
		if (stored.isPresent() && stored.get().farSince() == record.farSince()) {
			return stored.get();
		}
		// "Forçado" pelo comando de teste e ainda não usado: vale para esta sessão longe. Pode ser o da espera
		// (PENDING) ou o de uma sessão longe anterior que acabou sem conta (achado no teste, 2026-12-11: a viagem
		// de ida da expedição é uma sessão longe e a chegada, sem ninguém perto, abre outra sem passar pelo
		// onApplied). Uma sessão aplicada apaga a sua permissão no onApplied, então o "forçado" não sobra.
		boolean forced = stored.isPresent() && stored.get().forced();
		boolean allowed = EventRules.canStart(server, record, EVENT_ID, ImStillHereConfig.EVENTS_GOLEM_HELP_ENABLED.get(), 1,
				record.farSince());
		Optional<ResourceLocation> village = Optional.empty();
		boolean real = false;
		// A vila é procurada mesmo sem permissão: o comando de teste pode forçar a ajuda depois, com o JNPC já
		// longe, e aí a área da base não está mais carregada para o teste da vila de verdade.
		Optional<GlobalPos> work = workPoint(player, record);
		if (work.isPresent()) {
			village = knownVillage(player, work.get());
			real = village.isEmpty() && !onExpedition(player) && isRealVillage(server, work.get());
		}
		return new GolemGate(record.farSince(), allowed, forced, village, real, false);
	}

	/**
	 * Decide e grava a permissão da sessão longe que está começando. Chamado pelo FarClock.predictEnd ANTES
	 * da conta (a conta lê o que ficou gravado), com o JNPC ainda no mundo e a área do trabalho na base
	 * carregada (para o teste da vila de verdade).
	 *
	 * @param server o servidor
	 * @param player o JNPC (logo antes de sair do mundo)
	 * @param record a ficha da sessão longe (com farSince)
	 */
	public static void rememberGate(MinecraftServer server, ServerPlayer player, JnpcRecord record) {
		if (server == null) {
			return;
		}
		GolemGate gate = gate(server, player, record);
		EventSavedData.get(server).putGolem(record.uuid(), gate);
		if (gate.hasVillage() && (gate.allowed() || gate.forced())) {
			ImStillHere.LOGGER.debug("Golem help possible for the JNPC of {} near {}", record.name(), villageName(gate));
		}
	}

	/**
	 * Comando de teste ({@code /ish debug event 8}): força a ajuda do golem na primeira luta perto de vila da
	 * próxima conta longe, pulando a chance, o cooldown e o teto (a ajuda forçada não conta para eles). Com o
	 * JNPC já longe, vale para a sessão longe atual (a previsão do fim, feita antes, não sabia: é só um
	 * teste); com o JNPC no mundo ou o jogador online, vale para a próxima saída para longe. A vila continua
	 * sendo exigida.
	 *
	 * @param server o servidor
	 * @param uuid   o UUID do jogador do JNPC
	 * @param record a ficha do JNPC, ou vazio (jogador online, ainda sem JNPC)
	 * @return o resultado da última ajuda forçada (antes desta marca), se houver
	 */
	public static Optional<String> force(MinecraftServer server, UUID uuid, Optional<JnpcRecord> record) {
		Optional<String> last = Optional.ofNullable(LAST_FORCED_RESULT.remove(uuid));
		EventSavedData data = EventSavedData.get(server);
		Optional<GolemGate> stored = data.golem(uuid);
		if (record.isPresent() && record.get().farPos().isPresent() && stored.isPresent()
				&& stored.get().farSince() == record.get().farSince()) {
			data.putGolem(uuid, stored.get().withForced()); // longe: vale para a sessão longe atual
		} else {
			// No mundo (ou longe sem a permissão gravada): o gate() da próxima conta lê este "forçado".
			data.putGolem(uuid, new GolemGate(GolemGate.PENDING, false, true, Optional.empty(), false, false));
		}
		return last;
	}

	/**
	 * O ponto onde o JNPC trabalha longe: o lugar da expedição enquanto ela vai ou trabalha (fase GOING) ou,
	 * nas outras tarefas e na volta para casa, onde ele saiu do mundo (farPos). É o ponto do Achado
	 * (ExplorationFind.workPoint), com a diferença da volta: voltando, o JNPC não está mais no lugar.
	 *
	 * @param player o jogador (o .dat com a expedição)
	 * @param record a ficha (farPos)
	 * @return o ponto, ou vazio
	 */
	private static Optional<GlobalPos> workPoint(ServerPlayer player, JnpcRecord record) {
		return onExpedition(player) ? ExplorationFind.workPoint(player, record) : record.farPos();
	}

	/**
	 * @param player o jogador
	 * @return {@code true} se há uma expedição indo ou trabalhando no lugar (fase GOING)
	 */
	private static boolean onExpedition(ServerPlayer player) {
		ExpeditionState state = player.getData(ModAttachments.EXPEDITION_STATE);
		return state.active() && state.phase() == ExpeditionState.Phase.GOING && state.place().isPresent();
	}

	/**
	 * A vila conhecida mais perto do ponto de trabalho, dentro do raio: estruturas do catálogo do mundo e da
	 * lista do jogador (sem repetir) que estão na tag {@link #VILLAGES}. A da própria expedição também vale.
	 * A mais perto, e não uma sorteada: é a vila de onde o golem viria.
	 *
	 * @param player o jogador
	 * @param work   o ponto de trabalho
	 * @return o ID da estrutura, ou vazio
	 */
	private static Optional<ResourceLocation> knownVillage(ServerPlayer player, GlobalPos work) {
		ServerLevel level = player.level().getServer().getLevel(work.dimension());
		if (level == null) {
			return Optional.empty();
		}
		var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
		List<ExpeditionPlace> villages = ExplorationFind.knownStructures(player, work, ImStillHereConfig.EVENTS_GOLEM_HELP_RADIUS.get(),
				false, place -> registry.getHolder(place.id()).map(holder -> holder.is(VILLAGES)).orElse(false));
		return villages.stream()
				.min(Comparator.comparingDouble(place -> place.pos().pos().distSqr(work.pos())))
				.map(ExpeditionPlace::id);
	}

	/**
	 * Diz se o ponto é uma vila de verdade para o jogo (ServerLevel.isVillage: a até uma "seção" de 16
	 * blocos de uma seção com cama, sino ou local de trabalho ocupado por aldeão; é o mesmo teste da raid).
	 * Só com a área carregada: o jogo só acompanha os pontos de aldeões dos chunks carregados.
	 *
	 * @param server o servidor
	 * @param work   o ponto de trabalho
	 * @return {@code true} se é vila
	 */
	private static boolean isRealVillage(MinecraftServer server, GlobalPos work) {
		ServerLevel level = server.getLevel(work.dimension());
		return level != null && level.isLoaded(work.pos()) && level.isVillage(work.pos());
	}

	/**
	 * Nome da vila para o log e o comando de teste.
	 *
	 * @param gate a permissão
	 * @return o ID da estrutura, "vila de verdade" ou "nenhuma"
	 */
	static String villageName(GolemGate gate) {
		return gate.village().map(ResourceLocation::toString).orElse(gate.realVillage() ? "real village" : "none");
	}

	// ------------------------------------------------------------------------------------------
	// Aplicação na volta
	// ------------------------------------------------------------------------------------------

	/**
	 * A conta longe foi aplicada de verdade (FarClock.catchUp): se um golem ajudou, conta o evento (teto e
	 * cooldown), deixa o registro para o Diário e uma linha no log do radar. Em todo caso, apaga a permissão
	 * desta sessão longe (a próxima saída para longe decide de novo).
	 *
	 * <p>ORDEM: chamada depois do cálculo e antes de o login apagar a ficha do JNPC (o registro usa o número
	 * da sessão, createdAtMillis da ficha).
	 *
	 * <p>A ajuda forçada pelo comando de teste não conta para o teto nem para o cooldown (como nos eventos 3 a
	 * 7), mas deixa o registro, para o Diário poder ser conferido.
	 *
	 * <p>REGISTRO: o desfecho é "helped" (vila conhecida, com o lugar no detalhe) ou "base" (a vila de verdade
	 * da base, sem nome); o detalhe leva o monstro ("mob=") e o dano evitado em corações ("hearts=", 2 de vida
	 * = 1 coração, arredondado para baixo).
	 *
	 * @param player    quem recebeu a conta (o JNPC que voltou ou o jogador que entrou)
	 * @param farRecord a ficha da sessão longe aplicada
	 * @param help      a ajuda calculada, ou {@code null}
	 */
	public static void onApplied(ServerPlayer player, JnpcRecord farRecord, @Nullable Help help) {
		MinecraftServer server = player.level().getServer();
		if (server == null) {
			return;
		}
		EventSavedData data = EventSavedData.get(server);
		// A permissão gravada é apagada sempre, seja de que sessão longe for: esta conta já leu a que valia (a
		// desta sessão, ou um "forçado" esperando ou deixado por uma sessão anterior sem conta, que o gate() usou).
		// Achado no teste (2026-12-11): apagando só a desta sessão, um "forçado" de uma viagem sem conta ficava
		// gravado e valia de novo em todas as sessões seguintes.
		Optional<GolemGate> gate = data.golem(farRecord.uuid());
		if (gate.isPresent()) {
			data.removeGolem(farRecord.uuid());
		}
		if (help == null) {
			if (gate.isPresent() && gate.get().forced()) {
				// Comando de teste: diz por que o golem não ajudou (o comando mostra na próxima vez).
				LAST_FORCED_RESULT.put(farRecord.uuid(), gate.get().hasVillage()
						? "sem ajuda: nenhuma luta no ponto de trabalho perto da " + villageName(gate.get())
								+ " (ou o JNPC morreu nela)"
						: "sem ajuda: nenhuma vila conhecida a " + ImStillHereConfig.EVENTS_GOLEM_HELP_RADIUS.get()
								+ " blocos do trabalho (nem vila de verdade na base)");
				ImStillHere.LOGGER.info("Golem help for the JNPC of {}: none (forced; village: {})", farRecord.name(), villageName(gate.get()));
			}
			return;
		}
		if (!help.forced()) {
			long cooldown = (long) (ImStillHereConfig.EVENTS_GOLEM_HELP_COOLDOWN_HOURS.get() * EventRules.TICKS_PER_HOUR);
			EventRules.markStarted(server, farRecord, EVENT_ID, farRecord.farSince() + help.at() + cooldown);
		}
		int hearts = (int) Math.floor(help.avoided() / 2.0F);
		if (help.forced()) {
			LAST_FORCED_RESULT.put(farRecord.uuid(), String.format(java.util.Locale.ROOT, "luta contra %s perto da %s, %.1f de dano evitado",
					help.foe(), help.village().map(ResourceLocation::toString).orElse("vila de verdade da base"), help.avoided()));
		}
		String detail = "mob=" + help.foe() + " hearts=" + hearts
				+ help.village().map(id -> " place_kind=" + ExpeditionPlace.STRUCTURE + " place_id=" + id).orElse("");
		String outcome = help.village().isPresent() ? "helped" : "base";
		EventRules.addRecord(server, farRecord.uuid(), farRecord.createdAtMillis(), EVENT_ID, outcome, detail);
		String village = help.village().map(ResourceLocation::getPath).orElse("vila da base");
		// Log do radar: uma linha (a chave leva a sessão longe, para não juntar com outra).
		ActivityLog.add(farRecord.uuid(), "golem:" + farRecord.farSince(), String.format(java.util.Locale.ROOT,
				"um golem de ferro ajudou numa luta contra %s (%s): %.1f de dano evitado", help.foe().getPath(), village, help.avoided()));
		ImStillHere.LOGGER.info("Golem help for the JNPC of {}: fight against {} near {}, avoided {} damage{}", farRecord.name(),
				help.foe(), help.village().map(ResourceLocation::toString).orElse("a real village"),
				String.format(java.util.Locale.ROOT, "%.1f", help.avoided()), help.forced() ? " (forced)" : "");
	}

	// ------------------------------------------------------------------------------------------
	// O planejador usado pelo FarClock
	// ------------------------------------------------------------------------------------------

	/**
	 * Cria o planejador da Ajuda do golem para uma conta longe, ou {@code null} se nesta sessão longe não pode
	 * haver ajuda (sem permissão das regras comuns, nem forçada, ou sem vila perto do trabalho).
	 *
	 * @param player o jogador da conta (o JNPC, ou o jogador no login)
	 * @param record a ficha do JNPC (sessão longe)
	 * @param slots  as vagas do teto de eventos desta conta, divididas com o acampamento (ver EventSlots)
	 * @return o planejador, ou {@code null}
	 */
	public static @Nullable Planner planner(ServerPlayer player, JnpcRecord record, EventSlots slots) {
		MinecraftServer server = player.level().getServer();
		if (server == null) {
			return null;
		}
		GolemGate gate = gate(server, player, record);
		if ((!gate.allowed() && !gate.forced()) || !gate.hasVillage()) {
			return null;
		}
		long seed = record.farSince() ^ record.uuid().getMostSignificantBits() ^ SEED_SALT;
		return new Planner(gate, seed, slots);
	}

	/**
	 * Grava na permissão desta sessão longe se a previsão do fim calculou uma ajuda (a reserva da vaga do teto;
	 * ver EventSlots). Chamado pelo FarClock.predictEnd logo depois da previsão.
	 *
	 * @param server o servidor
	 * @param record a ficha da sessão longe (com farSince)
	 * @param help   a ajuda prevista, ou {@code null}
	 */
	public static void rememberPrediction(MinecraftServer server, JnpcRecord record, @Nullable Help help) {
		if (server == null) {
			return;
		}
		EventSavedData data = EventSavedData.get(server);
		data.golem(record.uuid()).filter(gate -> gate.farSince() == record.farSince())
				.ifPresent(gate -> data.putGolem(record.uuid(), gate.withPredicted(help != null && !help.forced())));
	}

	/**
	 * O resumo de uma ajuda calculada (prevista ou de verdade).
	 *
	 * @param at          quando foi a luta, em ticks desde o começo da sessão longe
	 * @param foe         o tipo do monstro da luta
	 * @param avoided     quanto dano o golem evitou (o que o JNPC deixou de tomar)
	 * @param village     o ID da estrutura de vila (vazio na vila de verdade da base)
	 * @param realVillage {@code true} se foi a vila de verdade da base (ServerLevel.isVillage)
	 * @param forced      {@code true} se veio do comando de teste
	 */
	public record Help(long at, ResourceLocation foe, float avoided, Optional<ResourceLocation> village, boolean realVillage, boolean forced) {
	}

	/**
	 * O planejador da Ajuda do golem de UMA conta longe: a cada luta no ponto de trabalho, sorteia se o golem
	 * entra e, na primeira vez que entra, guarda a luta. Criado por {@link #planner}; usado só dentro do
	 * FarClock.simulate.
	 *
	 * <p>ORDEM DE USO no laço do FarClock: depois de sortear a luta (FarCombat.Plan.fight), {@link #onFight}
	 * diz por quanto o dano é multiplicado; se a vida acabou nessa mesma luta, {@link #onDeath} desfaz a ajuda.
	 */
	public static final class Planner {

		/** A permissão e a vila desta sessão longe. */
		private final GolemGate gate;
		/** Sorteio de cada luta (semente própria, ver SEED_SALT). */
		private final RandomSource random;
		/** Quando o golem ajudou, em ticks da sessão longe (-1 = ainda não ajudou). */
		private long at = -1L;
		/** O monstro da luta com o golem. */
		private @Nullable ResourceLocation foe;
		/** Dano evitado na luta com o golem. */
		private float avoided;
		/** Depois de uma morte, nada mais é sorteado (a conta já parou, mas por segurança). */
		private boolean over;
		/** As vagas do teto de eventos desta conta (divididas com o acampamento). */
		private final EventSlots slots;

		/**
		 * @param gate a permissão e a vila
		 * @param seed  semente da sessão longe com o sal da Ajuda do golem
		 * @param slots as vagas do teto de eventos desta conta
		 */
		Planner(GolemGate gate, long seed, EventSlots slots) {
			this.gate = gate;
			this.random = RandomSource.create(seed);
			this.slots = slots;
		}

		/**
		 * Uma luta foi sorteada no ponto de trabalho: o golem entra nela? Só na primeira vez que o sorteio dá
		 * certo (events.golem_help_chance; forçada pelo comando de teste, na primeira luta). Todo chamado
		 * sorteia um número, mesmo depois da ajuda, para a sequência não depender de quando ela aconteceu.
		 *
		 * @param t      tick da luta, desde o começo da sessão longe
		 * @param foeId  o tipo do monstro
		 * @param damage o dano que o JNPC tomaria sem o golem (já com o bônus do Pedido de Socorro)
		 * @return o multiplicador do dano desta luta (1 = sem golem)
		 */
		public double onFight(long t, ResourceLocation foeId, float damage) {
			double roll = this.random.nextDouble();
			if (this.at >= 0L || this.over) {
				return 1.0;
			}
			if (!this.gate.forced() && roll >= ImStillHereConfig.EVENTS_GOLEM_HELP_CHANCE.get()) {
				return 1.0;
			}
			// O teto de eventos: o acampamento desta mesma conta pode ter pegado a última vaga (ver EventSlots).
			// Sem vaga, o golem não ajuda nesta luta; a próxima luta sorteia de novo (o acampamento não devolve
			// a vaga, então, na prática, não ajuda mais nesta conta). A forçada não usa vaga.
			if (!this.gate.forced() && !this.slots.take()) {
				return 1.0;
			}
			double multiplier = ImStillHereConfig.EVENTS_GOLEM_HELP_DAMAGE_MULTIPLIER.get();
			this.at = t;
			this.foe = foeId;
			this.avoided = (float) (damage * (1.0 - multiplier));
			return multiplier;
		}

		/**
		 * A vida do JNPC acabou numa luta. Se foi a luta com o golem, a ajuda não conta (decisão do usuário: o
		 * evento não fica registrado nem gasta o limite); a morte segue as regras normais.
		 *
		 * @param t tick da luta em que ele morreu
		 */
		public void onDeath(long t) {
			this.over = true;
			if (this.at == t) {
				if (!this.gate.forced()) {
					this.slots.giveBack(); // a ajuda desfeita não conta: a vaga volta
				}
				this.at = -1L;
				this.foe = null;
				this.avoided = 0.0F;
			}
		}

		/**
		 * O resumo da ajuda, se houve uma.
		 *
		 * @param simulated até onde a conta foi
		 * @return o resumo, ou {@code null} se nenhum golem ajudou
		 */
		public @Nullable Help summary(long simulated) {
			if (this.at < 0L || this.at > simulated || this.foe == null) {
				return null;
			}
			return new Help(this.at, this.foe, this.avoided, this.gate.village(), this.gate.realVillage(), this.gate.forced());
		}
	}
}
