/*
 * ModAttachments.java: os dados extras que o mod "pendura" nos jogadores.
 *
 * DATA ATTACHMENT (NeoForge): um valor extra que um mod prende a uma entidade (aqui, ao jogador),
 * sem mexer na classe do jogo. Com um "serializador" (Codec), o valor é gravado junto com a
 * entidade: no caso do jogador, dentro do arquivo playerdata/<uuid>.dat (o NeoForge o coloca no
 * bloco "neoforge:attachments" de Entity.saveWithoutId). Por isso ele viaja junto com o JNPC, que
 * lê e grava esse mesmo arquivo, sem nenhum código a mais.
 *
 * REGISTRO: tudo o que um mod cria no jogo (itens, blocos, attachments...) precisa ser registrado
 * com um nome único ("im_still_here:to_do_list_received"). O DeferredRegister do NeoForge guarda os
 * pedidos e os registra na hora certa do carregamento; para isso ele é ligado ao event bus do mod
 * (ver ImStillHere).
 *
 * MAPCODEC → CODEC (port para a 1.21.1): na 1.21.1, serialize(...) pede um Codec, não um MapCodec. Um
 * MapCodec ("campos soltos", como fieldOf("received")) vira Codec com .codec(): o valor é gravado como um
 * pequeno bloco com esse campo dentro, no mesmo formato que a versão 26.1.2 gravava.
 *
 * CONEXÕES: registrado por ImStillHere; BOOK_RECEIVED é usado pelo ToDoListBook; EXPEDITION_BAG, pela
 * ExpeditionBag (bolsa de expedição, Fase 3); OWNER_NOTICES, pela OwnerNotices (avisos do JNPC ao jogador);
 * FAR_CLOCK_APPLIED, pelo FarClock (simulação longe, Fase 4); TREE_CUT, pelo GatherBehavior (árvore
 * em corte, Fase 5); WORK_SESSION_START, pelo WorkPace (rendimento decrescente, Fase 5); PILLAR_BORROWED,
 * pela PillarClimb (blocos da torre tirados do inventário, Fase 5); EXPEDITION_PLACES e EXPEDITION_STATE,
 * pela expedição (ExpeditionPlaces, ExpeditionBehavior; Fase 5); JOURNAL_SESSION, JOURNAL_HISTORY e
 * JOURNAL_EXPEDITION, pelo Diário de Expedição (JournalRecorder; Fase 6, evento 2); JOURNAL_PENDING, pela
 * entrega do Diário (JournalBook); TREASURE_MAPS, pelo Mapa do tesouro (event/TreasureMaps; Fase 6, evento 3).
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import dev.imstillhere.ImStillHere;
import dev.imstillhere.ai.BridgeBuilder;
import dev.imstillhere.bag.ExpeditionBag;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Registro dos attachments do mod.
 */
public final class ModAttachments {

	/** Lista de registros pendentes do tipo "attachment", com o namespace do mod. */
	private static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
			DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ImStillHere.MOD_ID);

	/**
	 * "Livro já entregue": {@code true} depois que o jogador recebeu o To Do List no primeiro login.
	 *
	 * <ul>
	 *   <li>{@code builder(() -> false)}: quem nunca recebeu vale {@code false};</li>
	 *   <li>{@code serialize(...)}: grava no .dat do jogador (sem isso, o valor some ao sair);</li>
	 *   <li>{@code copyOnDeath()}: ao morrer e renascer, o jogo cria um jogador novo; sem esta opção o
	 *       valor voltaria a {@code false} e o jogador ganharia outro livro a cada morte.</li>
	 * </ul>
	 *
	 * <p>"Supplier": o valor real só existe depois do registro; {@code BOOK_RECEIVED.get()} o entrega.
	 */
	public static final Supplier<AttachmentType<Boolean>> BOOK_RECEIVED = ATTACHMENT_TYPES.register(
			"to_do_list_received",
			() -> AttachmentType.builder(() -> false)
					.serialize(Codec.BOOL.fieldOf("received").codec())
					.copyOnDeath()
					.build());

	/**
	 * A bolsa de expedição (itens e XP que o JNPC coletou), gravada no .dat do jogador junto com o
	 * inventário. O segundo argumento de {@code serialize} diz "só grave se não estiver vazia":
	 * jogadores sem bolsa não ganham uma chave vazia no arquivo.
	 *
	 * <p>{@code copyOnDeath}: se o jogador morrer antes de receber a bolsa, ela não some.
	 */
	public static final Supplier<AttachmentType<ExpeditionBag>> EXPEDITION_BAG = ATTACHMENT_TYPES.register(
			"expedition_bag",
			() -> AttachmentType.builder(() -> ExpeditionBag.EMPTY)
					.serialize(ExpeditionBag.CODEC.codec(), bag -> !bag.isEmpty())
					.copyOnDeath()
					.build());

	/**
	 * Avisos que o JNPC deixa para o jogador ler no próximo login (ex.: "não consegui guardar a bolsa no
	 * Baú de Expedição: o baú está cheio"). Uma lista de textos, gravada no .dat como a bolsa: o jogador
	 * está offline quando o problema acontece, e é esse .dat que ele lê ao entrar. Lista vazia não é
	 * gravada. Ver OwnerNotices.
	 */
	public static final Supplier<AttachmentType<List<String>>> OWNER_NOTICES = ATTACHMENT_TYPES.register(
			"owner_notices",
			() -> AttachmentType.<List<String>>builder(() -> List.of())
					.serialize(Codec.STRING.listOf().fieldOf("notices").codec(), notices -> !notices.isEmpty())
					.copyOnDeath()
					.build());

	/**
	 * Qual sessão longe (Fase 4) já foi aplicada a este jogador: o {@code farSince} da ficha da
	 * sessão cujo tempo passado (fome, comida comida) o FarClock já descontou. 0 = nenhuma.
	 *
	 * <p>POR QUE NO .dat E NÃO NA FICHA: este número é gravado no MESMO arquivo que o inventário. Se o
	 * servidor cair, os dois voltam juntos: ou a comida já foi comida E a sessão está marcada, ou
	 * nenhum dos dois. Assim a mesma sessão nunca é descontada duas vezes (nunca some comida a mais).
	 * Gravado só quando diferente de 0.
	 */
	public static final Supplier<AttachmentType<Long>> FAR_CLOCK_APPLIED = ATTACHMENT_TYPES.register(
			"far_clock_applied",
			() -> AttachmentType.builder(() -> 0L)
					.serialize(Codec.LONG.fieldOf("session").codec(), session -> session != 0L)
					.copyOnDeath()
					.build());

	/**
	 * A árvore que o JNPC está cortando na patrulha (Fase 5): os troncos e, com a escada caracol, o
	 * tronco 2x2 e a coluna de entrada. Gravada no .dat para o corte ser retomado quando o JNPC volta
	 * ao mundo ou depois de um reinício. Vazia não é gravada. Sem copyOnDeath: o jogador que morre não
	 * corta a árvore do JNPC. Ver TreeCut.
	 */
	public static final Supplier<AttachmentType<TreeCut>> TREE_CUT = ATTACHMENT_TYPES.register(
			"tree_cut",
			() -> AttachmentType.builder(() -> TreeCut.NONE)
					.serialize(TreeCut.CODEC.fieldOf("tree").codec(), cut -> !cut.isEmpty())
					.build());

	/**
	 * Quando a sessão do JNPC começou, no relógio do mundo (ticks de jogo da Overworld, que só andam com
	 * o servidor ligado). 0 = sem sessão. Pode ser negativo: o /ish debug worktime finge uma sessão mais
	 * velha que o próprio mundo (conta de WorkPace.sessionTicks continua certa). Gravado no .dat para valer depois de um reinício e enquanto o
	 * JNPC está longe; apagado no login do jogador. Sem copyOnDeath. Ver WorkPace.
	 */
	public static final Supplier<AttachmentType<Long>> WORK_SESSION_START = ATTACHMENT_TYPES.register(
			"work_session_start",
			() -> AttachmentType.builder(() -> 0L)
					.serialize(Codec.LONG.fieldOf("tick").codec(), tick -> tick != 0L)
					.build());

	/**
	 * Blocos que a torre do JNPC pegou EMPRESTADOS do inventário do jogador (Fase 5; a torre usa a bolsa
	 * primeiro e depois o inventário): quantos de cada item ainda estão na torre. Quando um bloco da
	 * torre volta, ele vai para o inventário enquanto houver "dívida" daquele item; senão, para a bolsa.
	 *
	 * <p>POR QUE NO .dat (e não na ficha do JNPC): é o mesmo arquivo do inventário. Se o servidor cair,
	 * o inventário e a dívida voltam juntos, e o bloco nunca é devolvido duas vezes nem para o lugar
	 * errado. Vazio não é gravado. Sem copyOnDeath. Ver PillarClimb.
	 */
	public static final Supplier<AttachmentType<Map<Item, Integer>>> PILLAR_BORROWED = ATTACHMENT_TYPES.register(
			"pillar_borrowed",
			() -> AttachmentType.<Map<Item, Integer>>builder(() -> Map.of())
					// unboundedMap: um mapa "id do item -> número" no arquivo (ex.: minecraft:oak_planks: 3).
					.serialize(Codec.unboundedMap(BuiltInRegistries.ITEM.byNameCodec(), Codec.INT).fieldOf("blocks").codec(),
							borrowed -> !borrowed.isEmpty())
					.build());

	/**
	 * Pontes temporárias do JNPC ainda de pé (Fase 5, item B7): onde estão, de que beira saíram e de
	 * onde veio cada bloco (bolsa ou inventário), para serem desmontadas mesmo depois de um crash, de
	 * um reinício ou de uma ida para longe.
	 *
	 * <p>POR QUE NO .dat (e não na ficha do JNPC): é o mesmo arquivo do inventário, como a dívida da
	 * torre (PILLAR_BORROWED). Lista vazia não é gravada. Sem copyOnDeath. Ver ai/BridgeBuilder.
	 */
	public static final Supplier<AttachmentType<List<BridgeBuilder.Built>>> TEMP_BRIDGES = ATTACHMENT_TYPES.register(
			"temp_bridges",
			() -> AttachmentType.<List<BridgeBuilder.Built>>builder(() -> List.of())
					.serialize(BridgeBuilder.Built.CODEC.listOf().fieldOf("bridges").codec(), bridges -> !bridges.isEmpty())
					.build());

	/**
	 * Lugares desbloqueados para expedições (pedido do usuário em 2026-12-07): biomas e estruturas que o
	 * jogador real já pisou, com a "foto" de cada um (ExpeditionPlace). Gravado no .dat, então o JNPC
	 * (mesmo arquivo) os conhece. {@code copyOnDeath}: morrer não apaga o que o jogador já explorou.
	 * Lista vazia não é gravada. Ver jnpc/ExpeditionPlaces.
	 */
	public static final Supplier<AttachmentType<List<ExpeditionPlace>>> EXPEDITION_PLACES = ATTACHMENT_TYPES.register(
			"expedition_places",
			() -> AttachmentType.<List<ExpeditionPlace>>builder(() -> List.of())
					.serialize(ExpeditionPlace.CODEC.listOf().fieldOf("places").codec(), places -> !places.isEmpty())
					.copyOnDeath()
					.build());

	/**
	 * A expedição em curso do JNPC (ExpeditionState): linha, destino e fase. Gravada no .dat para valer
	 * entre as saídas e voltas do mundo e depois de um reinício. Sem expedição não é gravada. Sem
	 * copyOnDeath: a morte do JNPC encerra a expedição.
	 */
	public static final Supplier<AttachmentType<ExpeditionState>> EXPEDITION_STATE = ATTACHMENT_TYPES.register(
			"expedition_state",
			() -> AttachmentType.builder(() -> ExpeditionState.NONE)
					.serialize(ExpeditionState.CODEC.fieldOf("expedition").codec(), state -> state.active())
					.build());

	/**
	 * A memória dos mapas do tesouro do jogador (Fase 6, evento 3): os tesouros já mapeados (para não
	 * repetir) e o tesouro mais perto de cada lugar de expedição já procurado (para não buscar de novo).
	 * Ver TreasureMapMemory e event/TreasureMaps. {@code copyOnDeath}: a morte do JNPC não apaga o que já
	 * foi mapeado. Vazia não é gravada.
	 */
	public static final Supplier<AttachmentType<TreasureMapMemory>> TREASURE_MAPS = ATTACHMENT_TYPES.register(
			"treasure_maps",
			() -> AttachmentType.builder(() -> TreasureMapMemory.NONE)
					.serialize(TreasureMapMemory.CODEC.fieldOf("treasure_maps").codec(), memory -> !memory.isEmpty())
					.copyOnDeath()
					.build());

	/**
	 * O registro da sessão do JNPC em andamento (Fase 6, evento 2: Diário de Expedição): contadores de
	 * itens, blocos, mobs, comida, depósitos, viagens e a morte, se houve. Ver JournalSession.
	 *
	 * <p>POR QUE NO .dat (e não nos dados do mundo): é o mesmo arquivo do inventário e da bolsa. Depois de
	 * um crash, os contadores e os itens voltam juntos, e o Diário nunca conta um item que a bolsa não tem.
	 *
	 * <p>ARMADILHA: o valor muda no lugar (JournalSession é mutável), então o padrão é um método que cria
	 * um objeto novo para cada jogador ({@code JournalSession::none}), nunca uma constante compartilhada.
	 * Sessão inativa não é gravada. {@code copyOnDeath}: com mod de lápide o JNPC morre de verdade, e o
	 * registro precisa sobreviver até o login do jogador.
	 */
	public static final Supplier<AttachmentType<JournalSession>> JOURNAL_SESSION = ATTACHMENT_TYPES.register(
			"journal_session",
			() -> AttachmentType.builder(JournalSession::none)
					.serialize(JournalSession.CODEC.fieldOf("session").codec(), JournalSession::active)
					.copyOnDeath()
					.build());

	/**
	 * O histórico do Diário de Expedição: as últimas sessões encerradas e o número da edição. Ver
	 * JournalHistory. Vazio não é gravado. {@code copyOnDeath}: morrer não apaga a história.
	 */
	public static final Supplier<AttachmentType<JournalHistory>> JOURNAL_HISTORY = ATTACHMENT_TYPES.register(
			"journal_history",
			() -> AttachmentType.builder(() -> JournalHistory.EMPTY)
					.serialize(JournalHistory.CODEC.fieldOf("history").codec(), history -> !history.isEmpty())
					.copyOnDeath()
					.build());

	/**
	 * O log da última expedição do JNPC, para a aventura do Diário de Expedição (Fase 6, evento 2). A
	 * próxima expedição sobrescreve. Mutável, como o JOURNAL_SESSION (padrão criado a cada vez). Sem log,
	 * não é gravado. {@code copyOnDeath}: o log da expedição em que o JNPC morreu precisa chegar ao Diário.
	 * Ver ExpeditionLog.
	 */
	public static final Supplier<AttachmentType<ExpeditionLog>> JOURNAL_EXPEDITION = ATTACHMENT_TYPES.register(
			"journal_expedition",
			() -> AttachmentType.builder(ExpeditionLog::none)
					.serialize(ExpeditionLog.CODEC.fieldOf("expedition").codec(), ExpeditionLog::exists)
					.copyOnDeath()
					.build());

	/**
	 * "Diário de Expedição pendente": {@code true} quando o livro não coube no inventário no login. A cada
	 * 5 s o JournalBook tenta de novo (o livro é montado outra vez pelo histórico: nada se perde). Gravado
	 * só quando {@code true}; {@code copyOnDeath} para o livro não sumir se o jogador morrer antes.
	 */
	public static final Supplier<AttachmentType<Boolean>> JOURNAL_PENDING = ATTACHMENT_TYPES.register(
			"journal_pending",
			() -> AttachmentType.builder(() -> false)
					.serialize(Codec.BOOL.fieldOf("pending").codec(), pending -> pending)
					.copyOnDeath()
					.build());

	/** Construtor privado: a classe só tem campos e métodos estáticos. */
	private ModAttachments() {
	}

	/**
	 * Liga o registro ao event bus do mod. Chamado uma vez, no construtor de ImStillHere.
	 *
	 * @param modEventBus event bus de carregamento do mod
	 */
	public static void register(IEventBus modEventBus) {
		// Apelidos com o nome antigo do mod (i_still_here:...), para o playerdata do 0.6.0-alpha ser lido
		// inteiro. Tem de vir antes de ligar ao bus: depois do RegisterEvent o NeoForge recusa apelidos.
		LegacyNameMigration.addLegacyAliases(ATTACHMENT_TYPES);
		ATTACHMENT_TYPES.register(modEventBus);
	}
}
