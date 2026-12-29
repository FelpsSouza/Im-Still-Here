/*
 * ImStillHereCommand.java: comandos do mod, só para operadores (OP). O comando se chama só /ish
 * (decisão do usuário em 2026-12-12, na troca do nome para I'm Still Here: os nomes longos
 * /istillhere e /imstillhere deixaram de existir).
 *   /ish list             -> lista os JNPCs ativos
 *   /ish clear <jogador>  -> remove o JNPC de um jogador, devolvendo o estado com segurança
 *   /ish <área> <chave> [valor] -> mostra ou altera a configuração (ver ConfigCommand)
 *   /ish debug event <número> [jogador] -> força o evento N da Fase 6 perto de quem digitou (hoje só
 *                                       o 1, Pedido de Socorro; sem jogador, usa o primeiro JNPC longe)
 *   /ish debug status [on|off] -> Debug Status Viewer: vida, fome, ação e chances acima dos JNPCs,
 *                                       só para quem digitou (sem on/off, inverte)
 *   /ish debug allList           -> todos os JNPCs registrados: no mundo, longe, viajando, na fila e mortos
 *   /ish debug resurrect <jogador> -> traz de volta um JNPC morto, onde ele morreu (sem desfazer a
 *                                       punição; o TAB sugere os mortos)
 *   /ish debug walk <jogador> <x y z> -> manda o JNPC andar até um bloco (teste do movimento)
 *   /ish debug restart <jogador> -> relê o livro do JNPC e recomeça as tarefas da primeira linha
 *   /ish debug hunger <jogador> <0-20> -> muda a fome do JNPC (testar comer e "sem comida")
 *   /ish debug speed <jogador> <fator> -> acelera o gasto de fome e o relógio do "sem comida"
 *   /ish debug starve <jogador>  -> o JNPC entra no "sem comida" agora
 *   /ish debug bag <jogador>     -> mostra a bolsa de expedição, o Baú de Expedição e os avisos do JNPC
 *   /ish debug depositfail <jogador> -> o próximo depósito do JNPC no baú falha de propósito
 *   /ish debug fillbag <jogador> -> enche a bolsa do JNPC com pedregulho e 50 de XP (teste)
 *   /ish debug pillarblocks <jogador> -> põe 32 de terra na bolsa do JNPC (blocos da torre, teste)
 *   /ish debug bagitem <jogador> "<item>" <quantidade> -> põe itens na bolsa do JNPC (teste)
 *   /ish debug worktime <jogador> <horas> -> finge que a sessão do JNPC dura N horas (testar o
 *                                       rendimento decrescente da Fase 5, etapa 4)
 *   /ish debug overflow <jogador> -> cria um baú de sobra para um jogador real (teste)
 *   /ish debug sleep <jogador> <x y z> -> um jogador real deita na cama, como num clique
 *                                       (testar que o JNPC não conta para o sono, Fase 5, etapa 6)
 *   /ish debug tools <jogador>   -> dá as ferramentas de teste: Debug Pickaxe, Debug Axe, Debug Shovel,
 *                                       Debug Hoe e Debug Shears (itens do jogo, de ferro, Eficiência V e
 *                                       inquebráveis; pedido do usuário em 2026-12-07)
 *   /ish debug tools <jogador> finite|infinite -> tira ou devolve o "inquebrável" das ferramentas
 *                                       Debug do inventário (para testar o desgaste)
 *   /ish debug packitem <jogador> <espaço> "<item>" <quantidade> -> põe itens DENTRO do item com
 *                                       inventário (mochila) de um espaço do inventário do jogador, pela API
 *                                       do NeoForge (teste da opção B das mochilas, Fase 5, etapa 8)
 *   /ish debug tp <jogador> <x y z>   -> traz o JNPC (no mundo) para o bloco, na mesma dimensão
 *   /ish debug tp <jogador> here      -> traz o JNPC para onde está quem digitou (teste: devolver o
 *                                       JNPC à área de testes quando ele cai ou foge para longe)
 *   /ish debug break <jogador> <x y z> -> o JNPC quebra um bloco ao alcance do braço (teste)
 *   /ish debug setchest <jogador> <x y z> -> grava o Baú de Expedição no livro (sem o clique)
 *   /ish debug risk <jogador>    -> mostra o perigo da área da tarefa (Fase 4, etapa 3)
 *   /ish debug combat <jogador> <minutos> [unknown] -> simula N minutos longe (fome e lutas) sem mudar
 *                                       nada (etapa 4); com "unknown", como se fossem terras desconhecidas
 *   /ish debug huntcheck <jogador> -> lista os animais perto do JNPC e diz se cada um pode ser caçado
 *   /ish debug farclock <jogador> <minutos> -> adianta o relógio de um JNPC longe (Fase 4, etapa 2)
 *   /ish debug places <jogador> [clear] -> lugares de expedição desbloqueados e expedição em curso;
 *                                       com "clear", apaga os do jogador e o catálogo do mundo (Fase 5)
 *   /ish debug sos <jogador> meet|far [alvo] -> força um Pedido de Socorro, situação A (JNPC no mundo)
 *                                       ou B (JNPC longe, perto do alvo ou de quem digitou) (Fase 6)
 * A lista completa, com exemplos e as outras ferramentas de debug, está no DEBUG_TOOLS.md da raiz.
 *
 * BRIGADIER: é a biblioteca de comandos do Minecraft. Um comando é montado como uma árvore:
 * "literal" é uma palavra fixa (list, clear), "argument" é um valor digitado (o nome do jogador),
 * "executes" é o código que roda quando o comando termina ali. "requires" filtra quem pode usar.
 *
 * CONEXÕES: registrado pelo evento RegisterCommandsEvent do NeoForge (ver ImStillHere);
 * lê JnpcSavedData e chama JnpcManager.remove; a parte de configuração fica em ConfigCommand.
 */
package dev.imstillhere.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import org.jetbrains.annotations.Nullable;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.imstillhere.ai.HuntRules;
import dev.imstillhere.ai.JnpcBrain;
import dev.imstillhere.bag.ExpeditionBag;
import dev.imstillhere.bag.ExpeditionChest;
import dev.imstillhere.bag.OverflowChests;
import dev.imstillhere.data.ModAttachments;
import dev.imstillhere.book.ToDoListBook;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.DangerProfile;
import dev.imstillhere.data.DeadJnpc;
import dev.imstillhere.data.JnpcRecord;
import dev.imstillhere.data.JnpcSavedData;
import dev.imstillhere.jnpc.DangerScanner;
import dev.imstillhere.jnpc.FarClock;
import dev.imstillhere.jnpc.FarCombat;
import dev.imstillhere.jnpc.JnpcManager;
import dev.imstillhere.jnpc.JnpcPlayer;
import dev.imstillhere.jnpc.WorkPace;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.Unit;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.food.FoodConstants;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.minecraft.world.phys.Vec3;

/**
 * Registro e execução dos comandos /ish.
 */
public final class ImStillHereCommand {

	/** Nome do argumento do /ish clear (aparece na dica do comando). */
	/** O nome do comando: /ish, a sigla de I'm Still Here (único nome desde 2026-12-12). */
	private static final String COMMAND_NAME = "ish";

	private static final String PLAYER_ARGUMENT = "jogador";

	/** Nome do argumento "número do evento" do /ish debug event. */
	private static final String EVENT_NUMBER_ARGUMENT = "number";

	/** Quantos eventos a Fase 6 terá (a tabela do PROXIMOS_PASSOS.md); o comando aceita de 1 a este. */
	private static final int EVENT_COUNT = 10;

	/** Nome do argumento do tipo de contratempo no /ish debug event 5 &lt;jogador&gt; &lt;tipo&gt;. */
	private static final String MISHAP_KIND_ARGUMENT = "tipo";

	/** Nome do argumento numérico dos comandos de teste (fome, velocidade). */
	private static final String VALUE_ARGUMENT = "valor";

	/** Menor e maior multiplicador aceitos pelo /ish debug speed (1 = normal). */
	private static final double MIN_DEBUG_SPEED = 0.01;
	private static final double MAX_DEBUG_SPEED = 10_000.0;

	/** Maior adiantamento aceito pelo /ish debug farclock: 30 dias, em minutos. */
	private static final double MAX_DEBUG_FAR_MINUTES = 30.0 * 24.0 * 60.0;

	/** XP somado pelo /ish debug fillbag. */
	private static final int DEBUG_FILL_XP = 50;

	/** Quantos blocos de terra o /ish debug pillarblocks põe na bolsa. */
	private static final int DEBUG_PILLAR_BLOCKS = 32;

	/** Pilhas criadas pelo /ish debug overflow (27 = um baú simples cheio). */
	private static final int DEBUG_OVERFLOW_STACKS = 27;

	/** Nome do argumento de item do /ish debug bagitem (ex.: "minecraft:jungle_sapling"). */
	private static final String ITEM_ARGUMENT = "item";

	/** Nome do argumento de quantidade do /ish debug bagitem. */
	private static final String COUNT_ARGUMENT = "quantidade";

	/** Nome do argumento "espaço do inventário" (0 a 35) do /ish debug packitem. */
	private static final String SLOT_ARGUMENT = "espaco";

	/** Máximo de horas do /ish debug worktime (uma semana). */
	private static final double MAX_DEBUG_WORK_HOURS = 168.0;

	/** Máximo de itens de uma vez no /ish debug bagitem (uma pilha cheia). */
	private static final int MAX_DEBUG_BAG_ITEMS = 64;

	/** Nome do argumento de posição dos comandos de teste. */
	private static final String POSITION_ARGUMENT = "posicao";

	/** Construtor privado: a classe só tem métodos estáticos e não deve ser instanciada. */
	private ImStillHereCommand() {
	}

	/**
	 * Evento do NeoForge "registre seus comandos". Dispara ao ligar o servidor e a cada /reload.
	 *
	 * @param event evento com o "despachante" de comandos do servidor
	 */
	public static void onRegisterCommands(RegisterCommandsEvent event) {
		register(event.getDispatcher());
	}

	/**
	 * Monta a árvore de comandos e a registra no servidor.
	 *
	 * <p>Permissão: {@code LEVEL_GAMEMASTERS} é o nível padrão de quem é OP (o mesmo de /tp e /give).
	 *
	 * @param dispatcher o "despachante" de comandos do servidor, onde os comandos são registrados
	 */
	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(buildRoot(COMMAND_NAME));
	}

	/**
	 * Monta a árvore inteira de comandos com um nome de raiz.
	 *
	 * @param name o nome da raiz ({@link #COMMAND_NAME}, "ish")
	 * @return a raiz, pronta para registrar
	 */
	private static LiteralArgumentBuilder<CommandSourceStack> buildRoot(String name) {
		LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(name)
				.requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("list")
						.executes(context -> list(context.getSource())))
				.then(Commands.literal("clear")
						.then(Commands.argument(PLAYER_ARGUMENT, StringArgumentType.word())
								// Sugestões do TAB: os nomes que têm JNPC registrado.
								.suggests((context, builder) -> SharedSuggestionProvider.suggest(
										JnpcSavedData.get(context.getSource().getServer()).all().stream().map(JnpcRecord::name),
										builder))
								.executes(ImStillHereCommand::clear)));
		// /ish debug ...: comandos de teste. "debug" é palavra reservada, como list e clear.
		root.then(Commands.literal("debug")
				// /ish debug event <número> [jogador]: comando de teste (pedido do usuário, 2026-12-09, para
				// gravar vídeos): força o evento de número N (ordem de criação da Fase 6) perto de quem digitou.
				// Ficava na raiz (/ish event) até 2026-12-09, quando o usuário pediu para movê-lo para
				// dentro do grupo debug, junto das outras ferramentas de teste.
				// /ish debug status [on|off]: o Debug Status Viewer, só para quem digitou (2026-12-09).
				.then(Commands.literal("status")
						.executes(context -> debugStatus(context, null))
						.then(Commands.literal("on")
								.executes(context -> debugStatus(context, true)))
						.then(Commands.literal("off")
								.executes(context -> debugStatus(context, false))))
				// /ish debug journal: monta de novo e entrega o Diário de Expedição de quem digitou, pelo
				// histórico gravado, sem precisar sair e entrar (Fase 6, evento 2; para testes).
				.then(Commands.literal("journal")
						.executes(context -> debugJournal(context.getSource())))
				// /ish debug cooldowns clear: zera os cooldowns dos eventos da Fase 6 de todos os JNPCs e o
				// de ajudante do Pedido de Socorro (pedido do usuário nos testes do evento 9, 2026-12-11).
				.then(Commands.literal("cooldowns").then(Commands.literal("clear")
						.executes(context -> {
							int cleared = dev.imstillhere.data.EventSavedData.get(context.getSource().getServer()).clearCooldowns();
							context.getSource().sendSuccess(() -> Component.literal("Cooldowns dos eventos zerados: " + cleared
									+ " (contagem da sessão e registros do Diário mantidos)."), true);
							return 1;
						})))
				// /ish debug allList: tudo o que o servidor tem registrado (no mundo, longe, viajando, fila e
				// mortos), uma linha por jogador (2026-12-09).
				.then(Commands.literal("allList")
						.executes(context -> debugAllList(context.getSource())))
				// /ish debug resurrect <jogador>: traz de volta um JNPC morto, onde ele morreu (2026-12-09).
				// O TAB sugere só os nomes com ficha de morto.
				.then(Commands.literal("resurrect")
						.then(Commands.argument(PLAYER_ARGUMENT, StringArgumentType.word())
								.suggests((context, builder) -> SharedSuggestionProvider.suggest(
										JnpcSavedData.get(context.getSource().getServer()).deadList().stream().map(DeadJnpc::name), builder))
								.executes(ImStillHereCommand::debugResurrect)))
				.then(Commands.literal("event")
						.then(Commands.argument(EVENT_NUMBER_ARGUMENT, IntegerArgumentType.integer(1, EVENT_COUNT))
								.executes(context -> forceEvent(context, null))
								.then(jnpcArgument()
										.executes(context -> forceEvent(context, StringArgumentType.getString(context, PLAYER_ARGUMENT)))
										// Contratempos (evento 5): o tipo, "tempestade" ou "perder".
										.then(Commands.argument(MISHAP_KIND_ARGUMENT, StringArgumentType.word())
												.suggests((context, builder) -> SharedSuggestionProvider.suggest(List.of("tempestade", "perder"), builder))
												.executes(context -> forceMishap(context.getSource(), StringArgumentType.getString(context, PLAYER_ARGUMENT),
														StringArgumentType.getString(context, MISHAP_KIND_ARGUMENT)))))))
				.then(Commands.literal("tools")
						.then(Commands.argument(PLAYER_ARGUMENT, EntityArgument.player())
								.executes(ImStillHereCommand::debugTools)
								.then(Commands.literal("finite")
										.executes(context -> debugToolsUnbreakable(context, false)))
								.then(Commands.literal("infinite")
										.executes(context -> debugToolsUnbreakable(context, true)))))
				.then(Commands.literal("walk")
						.then(jnpcArgument()
								.then(Commands.argument(POSITION_ARGUMENT, BlockPosArgument.blockPos())
										.executes(ImStillHereCommand::debugWalk))))
				.then(Commands.literal("restart")
						.then(jnpcArgument()
								.executes(ImStillHereCommand::debugRestart)))
				.then(Commands.literal("hunger")
						.then(jnpcArgument()
								.then(Commands.argument(VALUE_ARGUMENT, IntegerArgumentType.integer(0, FoodConstants.MAX_FOOD))
										.executes(ImStillHereCommand::debugHunger))))
				.then(Commands.literal("speed")
						.then(jnpcArgument()
								.then(Commands.argument(VALUE_ARGUMENT, DoubleArgumentType.doubleArg(MIN_DEBUG_SPEED, MAX_DEBUG_SPEED))
										.executes(ImStillHereCommand::debugSpeed))))
				.then(Commands.literal("starve")
						.then(jnpcArgument()
								.executes(ImStillHereCommand::debugStarve)))
				.then(Commands.literal("bag")
						.then(jnpcArgument()
								.executes(ImStillHereCommand::debugBag)))
				.then(Commands.literal("depositfail")
						.then(jnpcArgument()
								.executes(ImStillHereCommand::debugDepositFail)))
				.then(Commands.literal("fillbag")
						.then(jnpcArgument()
								.executes(ImStillHereCommand::debugFillBag)))
				.then(Commands.literal("packitem")
						.then(Commands.argument(PLAYER_ARGUMENT, EntityArgument.player())
								.then(Commands.argument(SLOT_ARGUMENT, IntegerArgumentType.integer(0, 35))
										.then(Commands.argument(ITEM_ARGUMENT, StringArgumentType.string())
												.then(Commands.argument(COUNT_ARGUMENT, IntegerArgumentType.integer(1, MAX_DEBUG_BAG_ITEMS))
														.executes(ImStillHereCommand::debugPackItem))))))
				.then(Commands.literal("bagitem")
						.then(jnpcArgument()
								.then(Commands.argument(ITEM_ARGUMENT, StringArgumentType.string())
										.then(Commands.argument(COUNT_ARGUMENT, IntegerArgumentType.integer(1, MAX_DEBUG_BAG_ITEMS))
												.executes(ImStillHereCommand::debugBagItem)))))
				.then(Commands.literal("worktime")
						.then(jnpcArgument()
								.then(Commands.argument(VALUE_ARGUMENT, DoubleArgumentType.doubleArg(0.0, MAX_DEBUG_WORK_HOURS))
										.executes(ImStillHereCommand::debugWorkTime))))
				.then(Commands.literal("pillarblocks")
						.then(jnpcArgument()
								.executes(ImStillHereCommand::debugPillarBlocks)))
				.then(Commands.literal("overflow")
						.then(Commands.argument(PLAYER_ARGUMENT, EntityArgument.player())
								.executes(ImStillHereCommand::debugOverflow)))
				.then(Commands.literal("sleep")
						.then(Commands.argument(PLAYER_ARGUMENT, EntityArgument.player())
								.then(Commands.argument(POSITION_ARGUMENT, BlockPosArgument.blockPos())
										.executes(ImStillHereCommand::debugSleep))))
				.then(Commands.literal("tp")
						.then(jnpcArgument()
								.then(Commands.argument(POSITION_ARGUMENT, BlockPosArgument.blockPos())
										.executes(context -> debugTp(context,
												Vec3.atBottomCenterOf(BlockPosArgument.getLoadedBlockPos(context, POSITION_ARGUMENT)))))
								.then(Commands.literal("here")
										.executes(context -> debugTp(context, context.getSource().getPosition())))))
				.then(Commands.literal("break")
						.then(jnpcArgument()
								.then(Commands.argument(POSITION_ARGUMENT, BlockPosArgument.blockPos())
										.executes(ImStillHereCommand::debugBreak))))
				.then(Commands.literal("setchest")
						.then(jnpcArgument()
								.then(Commands.argument(POSITION_ARGUMENT, BlockPosArgument.blockPos())
										.executes(ImStillHereCommand::debugSetChest))))
				.then(Commands.literal("huntcheck")
						.then(jnpcArgument()
								.executes(ImStillHereCommand::debugHuntCheck)))
				.then(Commands.literal("farclock")
						.then(jnpcArgument()
								.then(Commands.argument(VALUE_ARGUMENT, DoubleArgumentType.doubleArg(0.0, MAX_DEBUG_FAR_MINUTES))
										.executes(ImStillHereCommand::debugFarClock))))
				.then(Commands.literal("risk")
						.then(jnpcArgument()
								.executes(ImStillHereCommand::debugRisk)))
				.then(Commands.literal("combat")
						.then(jnpcArgument()
								.then(Commands.argument(VALUE_ARGUMENT, DoubleArgumentType.doubleArg(1.0, MAX_DEBUG_FAR_MINUTES))
										.executes(context -> debugCombat(context, false))
										.then(Commands.literal("unknown")
												.executes(context -> debugCombat(context, true))))))
				// Fase 6, evento 1: força um Pedido de Socorro, sem a chance e sem as regras comuns (para testes).
				// meet = situação A (JNPC no mundo); far = situação B (JNPC em dados), perto de quem digitou ou
				// do jogador dado.
				.then(Commands.literal("sos")
						.then(jnpcArgument()
								.then(Commands.literal("meet")
										.executes(ImStillHereCommand::debugSosMeet))
								.then(Commands.literal("far")
										.executes(context -> debugSosFar(context, null))
										.then(Commands.argument("target", StringArgumentType.word())
												.suggests((context, builder) -> SharedSuggestionProvider.suggest(
														context.getSource().getServer().getPlayerList().getPlayers().stream()
																.filter(player -> !(player instanceof JnpcPlayer)).map(ServerPlayer::getScoreboardName), builder))
												.executes(context -> debugSosFar(context, StringArgumentType.getString(context, "target")))))))
				// Expedição (Fase 5): lugares desbloqueados e andamento de um jogador online ou de um JNPC no mundo.
				.then(Commands.literal("places")
						.then(Commands.argument(PLAYER_ARGUMENT, StringArgumentType.word())
								.suggests((context, builder) -> SharedSuggestionProvider.suggest(
										context.getSource().getServer().getPlayerList().getPlayers().stream().map(ServerPlayer::getScoreboardName), builder))
								.executes(ImStillHereCommand::debugPlaces)
								.then(Commands.literal("clear")
										.executes(context -> {
											ServerPlayer target = context.getSource().getServer().getPlayerList()
													.getPlayerByName(StringArgumentType.getString(context, PLAYER_ARGUMENT));
											if (target == null) {
												context.getSource().sendFailure(Component.literal("Jogador não está no servidor."));
												return 0;
											}
											dev.imstillhere.jnpc.ExpeditionPlaces.clear(target);
											// O catálogo do mundo também: senão ele guardaria as fotos antigas (o catálogo só
											// aceita um lugar novo longe dos que já tem; ver ExpeditionPlaces.unlock).
											dev.imstillhere.data.ExpeditionCatalog.get(context.getSource().getServer()).clear();
											context.getSource().sendSuccess(() -> Component.literal("Lugares e expedição de "
													+ target.getScoreboardName() + " apagados, e o catálogo do mundo também."), true);
											return 1;
										})))));
		// /ish <área> <chave> [valor]: as áreas da config (follow, potions, patrol, raids).
		ConfigCommand.attach(root);
		return root;
	}

	/**
	 * /ish debug status [on|off]: liga ou desliga o Debug Status Viewer para quem digitou (sem on/off,
	 * inverte). Com ele ligado, cada JNPC no mundo mostra acima do nick a vida (vermelho), a fome e a
	 * saciedade (laranja), a ação e a chance de vencer o alvo. Só quem ligou vê; ver StatusViewer.
	 *
	 * @param context o contexto do comando
	 * @param on      {@code true} liga, {@code false} desliga, {@code null} inverte
	 * @return 1 se ficou ligado, 0 se ficou desligado ou se não foi digitado por um jogador
	 */
	private static int debugStatus(CommandContext<CommandSourceStack> context, @Nullable Boolean on) {
		CommandSourceStack source = context.getSource();
		ServerPlayer player = source.getPlayer();
		if (player == null || player instanceof JnpcPlayer) {
			source.sendFailure(Component.literal("Use este comando no jogo: o texto aparece só para quem digita."));
			return 0;
		}
		boolean enabled = dev.imstillhere.jnpc.StatusViewer.toggle(player, on);
		source.sendSuccess(() -> Component.literal(enabled
				? "Debug Status Viewer ligado: vida, fome, ação e chances acima dos JNPCs (só você vê)."
				: "Debug Status Viewer desligado."), false);
		return enabled ? 1 : 0;
	}

	/**
	 * /ish debug allList: lista todos os JNPCs registrados no servidor, com o estado de cada um.
	 * Diferente do /ish list (só os ativos, com muitos detalhes), mostra também os mortos que
	 * ainda podem ser ressuscitados, numa linha curta por jogador. Não muda nada.
	 *
	 * <p>Estados: "no mundo" (com IA, perto de um jogador), "longe" (só dados), "viajando" (para casa),
	 * "na fila" (limite de JNPCs cheio), "morto" (ficha de morto; ver DeadJnpc) e "registrado, fora do
	 * mundo" (ficha sem JNPC: não deveria acontecer; /ish clear limpa).
	 *
	 * @param source quem digitou
	 * @return quantos registros foram listados
	 */
	private static int debugAllList(CommandSourceStack source) {
		MinecraftServer server = source.getServer();
		JnpcSavedData data = JnpcSavedData.get(server);
		long now = System.currentTimeMillis();
		long gameTime = server.overworld().getGameTime();
		List<String> lines = new ArrayList<>();
		for (JnpcRecord record : data.all()) {
			ServerPlayer player = server.getPlayerList().getPlayer(record.uuid());
			String state;
			if (player instanceof JnpcPlayer jnpc) {
				state = "no mundo em " + jnpc.blockPosition().toShortString() + " (" + jnpc.level().dimension().location() + "), "
						+ (jnpc.brain() != null ? jnpc.brain().describe() : "parado");
			} else if (record.isTraveling()) {
				state = travelText(record) + ", chega em " + Math.max(0L, (record.arrivalAtMillis() - now) / 1000L) + " s";
			} else if (record.isFar()) {
				// Minutos pelo relógio do mundo: 1200 ticks por minuto.
				state = "longe (só dados) em " + record.farPos().orElseThrow().pos().toShortString() + " ("
						+ record.farPos().orElseThrow().dimension().location() + ") há "
						+ Math.max(0L, (gameTime - record.farSince()) / 1200L) + " min";
			} else {
				state = "registrado, fora do mundo (use /ish clear)";
			}
			lines.add(record.name() + ": " + state + ", sessão há " + (now - record.createdAtMillis()) / 60_000L + " min");
		}
		int position = 0;
		for (JnpcRecord record : data.queued()) {
			lines.add(record.name() + ": na fila, posição " + (++position));
		}
		for (DeadJnpc dead : data.deadList()) {
			lines.add(dead.name() + ": morto em " + dead.deathPos().pos().toShortString() + " ("
					+ dead.deathPos().dimension().location() + ")" + (dead.killer().isEmpty() ? "" : " por " + dead.killer())
					+ " há " + (now - dead.diedAtMillis()) / 60_000L + " min (pode ressuscitar)");
		}
		if (lines.isEmpty()) {
			source.sendSuccess(() -> Component.literal("Nenhum JNPC registrado no servidor."), false);
			return 0;
		}
		source.sendSuccess(() -> Component.literal("JNPCs registrados: " + data.all().size() + " ativo(s) de "
				+ ImStillHereConfig.BALANCE_MAX_JNPCS.get() + ", " + data.queued().size() + " na fila, "
				+ data.deadList().size() + " morto(s)"), false);
		for (String line : lines) {
			source.sendSuccess(() -> Component.literal("- " + line), false);
		}
		return lines.size();
	}

	/**
	 * /ish debug resurrect &lt;jogador&gt;: ressuscita o JNPC morto do jogador, onde ele morreu, com
	 * vida e fome cheias e as tarefas recomeçando da primeira linha do livro. A punição da morte não é
	 * desfeita. O trabalho fica em JnpcManager.resurrect.
	 *
	 * @param context o contexto do comando
	 * @return 1 se ressuscitou, 0 se foi recusado (motivo na resposta)
	 */
	private static int debugResurrect(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		String name = StringArgumentType.getString(context, PLAYER_ARGUMENT);
		String why = JnpcManager.resurrect(source.getServer(), name);
		if (why != null) {
			source.sendFailure(Component.literal("JNPC não ressuscitado: " + why + "."));
			return 0;
		}
		source.sendSuccess(() -> Component.literal("JNPC de " + name + " ressuscitado onde morreu."), true);
		return 1;
	}

	/**
	 * /ish debug event &lt;número&gt; [jogador]: força um evento perto de quem digitou (ferramenta de teste e
	 * de gravação de vídeo). Hoje só existe o evento 1, o Pedido de Socorro: ele nasce na situação B, com um
	 * JNPC longe (em dados), num ponto a events.sos_min_distance a _max_distance blocos de quem digitou, numa
	 * direção sorteada. Sem nome de JNPC, usa o primeiro JNPC longe que não seja o de quem digitou.
	 *
	 * <p>Para as gravações: no sucesso o comando fica calado (nada de "pedido forçado" no chat; só os erros
	 * aparecem) e o cooldown de ajudante de quem digitou é zerado, para a recompensa aparecer sempre.
	 *
	 * @param context  o contexto do comando
	 * @param jnpcName o nome do jogador do JNPC, ou {@code null} para escolher sozinho
	 * @return 1 se deu certo, 0 se não
	 */
	private static int forceEvent(CommandContext<CommandSourceStack> context, @Nullable String jnpcName) {
		CommandSourceStack source = context.getSource();
		int number = IntegerArgumentType.getInteger(context, EVENT_NUMBER_ARGUMENT);
		if (number == 4) {
			// Acampamento: força na próxima noite da conta longe (precisa do nome do jogador do JNPC). Vem antes
			// da checagem de jogador: o acampamento não nasce perto de quem digita, então vale também no console.
			if (jnpcName == null) {
				source.sendFailure(Component.literal("Use /ish debug event 4 <jogador> (o JNPC que vai acampar)."));
				return 0;
			}
			return debugCamp(source, jnpcName);
		}
		if (number == 6) {
			// Achado de exploração: força na próxima conta longe (precisa do nome; vale também no console).
			if (jnpcName == null) {
				source.sendFailure(Component.literal("Use /ish debug event 6 <jogador> (o JNPC que vai achar o baú)."));
				return 0;
			}
			return debugExplorationFind(source, jnpcName);
		}
		if (number == 7) {
			// Escavação: força na próxima conta longe (precisa do nome; vale também no console).
			if (jnpcName == null) {
				source.sendFailure(Component.literal("Use /ish debug event 7 <jogador> (o JNPC que vai escavar)."));
				return 0;
			}
			return debugExcavation(source, jnpcName);
		}
		if (number == 8) {
			// Ajuda do golem: força na próxima conta longe (precisa do nome; vale também no console).
			if (jnpcName == null) {
				source.sendFailure(Component.literal("Use /ish debug event 8 <jogador> (o JNPC que o golem vai ajudar)."));
				return 0;
			}
			return debugGolemHelp(source, jnpcName);
		}
		if (number == 9) {
			// Retorno triunfal: força na próxima chegada ao vivo à base (precisa do nome; vale também no console).
			if (jnpcName == null) {
				source.sendFailure(Component.literal("Use /ish debug event 9 <jogador> (o JNPC que vai comemorar a volta)."));
				return 0;
			}
			return debugTriumphantReturn(source, jnpcName);
		}
		if (number == 10) {
			// Saudação: força na próxima aproximação de um jogador ao JNPC no mundo (precisa do nome; vale no console).
			if (jnpcName == null) {
				source.sendFailure(Component.literal("Use /ish debug event 10 <jogador> (o JNPC que vai cumprimentar)."));
				return 0;
			}
			return debugGreeting(source, jnpcName);
		}
		if (number == 5) {
			// Contratempos: precisa do nome e do tipo (vale também no console, como o acampamento).
			source.sendFailure(Component.literal("Use /ish debug event 5 <jogador> <tempestade|perder>."));
			return 0;
		}
		ServerPlayer player = source.getPlayer();
		if (player == null || player instanceof JnpcPlayer) {
			source.sendFailure(Component.literal("Use este comando no jogo (o evento nasce perto de quem digita)."));
			return 0;
		}
		if (number == 2) {
			return debugJournal(source); // Diário de Expedição: o livro de quem digitou, montado de novo
		}
		if (number == 3) {
			// Mapa do tesouro: sem nome, só a medição da busca; com nome, o caminho completo.
			return jnpcName == null ? debugTreasureMapHere(source, player) : debugTreasureMap(source, jnpcName);
		}
		if (number != 1) {
			source.sendFailure(Component.literal("Evento " + number + " ainda não implementado."));
			return 0;
		}
		JnpcSavedData data = JnpcSavedData.get(source.getServer());
		Optional<JnpcRecord> record = jnpcName != null ? data.findByName(jnpcName)
				: data.all().stream().filter(JnpcRecord::isFar).filter(r -> !r.uuid().equals(player.getUUID())).findFirst();
		if (record.isEmpty()) {
			source.sendFailure(Component.literal("Nenhum JNPC longe (só dados) para o Pedido de Socorro."));
			return 0;
		}
		String why = dev.imstillhere.event.SosEvents.startFar(source.getServer(), record.get(), player, true);
		if (why != null) {
			source.sendFailure(Component.literal("Pedido de Socorro não criado: " + why + "."));
			return 0;
		}
		dev.imstillhere.data.EventSavedData.get(source.getServer()).setHelperReadyAt(player.getUUID(), 0L);
		return 1;
	}

	/**
	 * /ish debug event 3 (sem nome): faz um mapa do tesouro a partir de onde quem digitou está e o
	 * põe no inventário dele (o que não couber cai aos pés), mostrando no chat para onde o mapa aponta e
	 * QUANTO TEMPO A BUSCA LEVOU. Serve para medir a busca de estrutura do jogo em lugares diferentes antes
	 * de usá-la na conta longe (etapa 2 do evento 3). Não grava nada: nem registro, nem lista de tesouros.
	 *
	 * <p>A semente do sorteio vem do relógio do sistema: cada uso é um sorteio novo.
	 *
	 * @param source quem digitou
	 * @param player o jogador que digitou (a origem da busca)
	 * @return 1 se saiu um mapa com alvo, 0 se não
	 */
	private static int debugTreasureMapHere(CommandSourceStack source, ServerPlayer player) {
		dev.imstillhere.event.TreasureMaps.Found found = dev.imstillhere.event.TreasureMaps.roll(player.serverLevel(), player.position(),
				player.getLuck(), System.nanoTime());
		for (ItemStack stack : found.items()) {
			if (!player.getInventory().add(stack) && !stack.isEmpty()) {
				player.drop(stack, false); // inventário cheio: aos pés, sem jogar longe
			}
		}
		String time = String.format(java.util.Locale.ROOT, "%.1f ms", found.millis());
		if (found.treasure() == null) {
			source.sendFailure(Component.literal("Nenhum tesouro achado a partir daqui (busca de " + time + "). Saiu um mapa vazio comum."));
			return 0;
		}
		BlockPos treasure = found.treasure();
		int distance = (int) Math.round(Math.sqrt(player.blockPosition().distToLowCornerSqr(treasure.getX(), player.getY(), treasure.getZ())));
		source.sendSuccess(() -> Component.literal("Mapa do tesouro: X " + treasure.getX() + ", Z " + treasure.getZ() + " (a " + distance
				+ " blocos). Busca: " + time + "."), false);
		return 1;
	}

	/**
	 * /ish debug event 5 &lt;jogador&gt; &lt;tempestade|perder&gt;: força um Contratempo, pulando a chance, o
	 * cooldown e o teto (não conta para eles), mas com o registro do Diário (como os eventos 3 e 4 forçados).
	 * <ul>
	 *   <li>{@code perder}: a próxima viagem do JNPC (ida ou volta da expedição, ou volta para casa) sai com o
	 *       tempo a mais. A marca fica só na memória (some num reinício).</li>
	 *   <li>{@code tempestade}: com o JNPC longe numa expedição cujo lugar pode ter tempestade, a tempestade
	 *       começa agora (ou na chegada, se ele está na viagem de ida), com a duração da trovoada real se houver
	 *       uma, senão {@link dev.imstillhere.event.MishapEvents#FORCED_STORM_MINUTES} min. Vale no console.</li>
	 * </ul>
	 *
	 * @param source   quem digitou
	 * @param jnpcName o nome do jogador do JNPC
	 * @param kind     "tempestade" ou "perder"
	 * @return 1 se deu certo, 0 se não (motivo na resposta)
	 */
	private static int forceMishap(CommandSourceStack source, String jnpcName, String kind) {
		Optional<JnpcRecord> record = JnpcSavedData.get(source.getServer()).findByName(jnpcName);
		if (kind.equals("perder")) {
			// Também com o jogador online (ainda sem JNPC): a primeira viagem do JNPC dele, logo depois do logout
			// (ex.: a ida da expedição), já sai perdida. Achado no teste: sem isso, não dava para forçar essa viagem.
			ServerPlayer online = source.getServer().getPlayerList().getPlayerByName(jnpcName);
			java.util.UUID uuid = record.map(JnpcRecord::uuid).orElse(online == null || online instanceof JnpcPlayer ? null : online.getUUID());
			if (uuid == null) {
				source.sendFailure(Component.literal("Nenhum JNPC nem jogador online chamado " + jnpcName + "."));
				return 0;
			}
			dev.imstillhere.event.MishapEvents.forceLost(uuid);
			source.sendSuccess(() -> Component.literal("O JNPC de " + jnpcName + " vai se perder na próxima viagem (ida ou volta da expedição, ou volta para casa)."), false);
			return 1;
		}
		if (record.isEmpty()) {
			source.sendFailure(Component.literal("Nenhum JNPC para " + jnpcName + "."));
			return 0;
		}
		if (!kind.equals("tempestade")) {
			source.sendFailure(Component.literal("Tipo desconhecido: use tempestade ou perder."));
			return 0;
		}
		String why = dev.imstillhere.event.MishapEvents.forceStorm(source.getServer(), record.get());
		if (why != null) {
			source.sendFailure(Component.literal("Tempestade não forçada: " + why + "."));
			return 0;
		}
		source.sendSuccess(() -> Component.literal("Tempestade forçada para o JNPC de " + jnpcName + " (resultado na volta, no log e no radar)."), false);
		return 1;
	}

	/**
	 * /ish debug event 6 &lt;jogador&gt;: força o Achado de exploração na próxima conta longe do JNPC (volta
	 * ao mundo ou login do jogador), pulando o tempo de trabalho, a chance, o cooldown e o teto (não conta para
	 * eles), mas com o registro do Diário. Continuam valendo as condições do lugar: uma estrutura conhecida com
	 * baú na foto no raio do trabalho longe. Vale também com o jogador online (ainda sem JNPC): a marca espera a
	 * primeira conta longe dele.
	 *
	 * <p>O resultado sai no log ("Exploration find of ... (forced)") e, se houve achado, no log do radar e no
	 * Diário. Como ele só chega depois, a resposta mostra também o resultado do último achado forçado deste
	 * JNPC, se houver (usar o comando de novo depois da conta longe mostra o que aconteceu e marca de novo).
	 *
	 * @param source   quem digitou
	 * @param jnpcName o nome do jogador do JNPC
	 * @return 1 se ficou marcado, 0 se não há JNPC nem jogador com esse nome
	 */
	private static int debugExplorationFind(CommandSourceStack source, String jnpcName) {
		Optional<JnpcRecord> record = JnpcSavedData.get(source.getServer()).findByName(jnpcName);
		ServerPlayer online = source.getServer().getPlayerList().getPlayerByName(jnpcName);
		java.util.UUID uuid = record.map(JnpcRecord::uuid).orElse(online == null || online instanceof JnpcPlayer ? null : online.getUUID());
		if (uuid == null) {
			source.sendFailure(Component.literal("Nenhum JNPC nem jogador online chamado " + jnpcName + "."));
			return 0;
		}
		Optional<String> last = dev.imstillhere.event.ExplorationFind.lastForcedResult(uuid);
		dev.imstillhere.event.ExplorationFind.forceNextFarRoll(uuid);
		source.sendSuccess(() -> Component.literal("Achado de exploração forçado para o JNPC de " + jnpcName
				+ ": sai na próxima conta longe (volta ao mundo ou login; resultado no log)."
				+ last.map(text -> " Último achado forçado: " + text + ".").orElse("")), false);
		return 1;
	}

	/**
	 * /ish debug event 7 &lt;jogador&gt;: força a Escavação na próxima conta longe do JNPC (volta ao mundo
	 * ou login do jogador), pulando o tempo de trabalho, a chance, o cooldown e o teto (não conta para eles),
	 * mas com o registro do Diário e o desgaste DE VERDADE do pincel. Continuam valendo as condições: um
	 * pincel no inventário (tag jnpc_brushes) com durabilidade para 1 bloco e uma estrutura conhecida com
	 * blocos suspeitos na foto no raio do trabalho longe (a da própria expedição vale). Vale também com o
	 * jogador online (ainda sem JNPC): a marca espera a primeira conta longe dele.
	 *
	 * <p>O resultado sai no log ("Excavation of ... (forced)") e, se houve escavação, no log do radar e no
	 * Diário. Usar o comando de novo depois da conta longe mostra o resultado da última escavação forçada
	 * deste JNPC e marca de novo (como o do evento 6).
	 *
	 * @param source   quem digitou
	 * @param jnpcName o nome do jogador do JNPC
	 * @return 1 se ficou marcado, 0 se não há JNPC nem jogador com esse nome
	 */
	private static int debugExcavation(CommandSourceStack source, String jnpcName) {
		Optional<JnpcRecord> record = JnpcSavedData.get(source.getServer()).findByName(jnpcName);
		ServerPlayer online = source.getServer().getPlayerList().getPlayerByName(jnpcName);
		java.util.UUID uuid = record.map(JnpcRecord::uuid).orElse(online == null || online instanceof JnpcPlayer ? null : online.getUUID());
		if (uuid == null) {
			source.sendFailure(Component.literal("Nenhum JNPC nem jogador online chamado " + jnpcName + "."));
			return 0;
		}
		Optional<String> last = dev.imstillhere.event.ExcavationEvent.lastForcedResult(uuid);
		dev.imstillhere.event.ExcavationEvent.forceNextFarRoll(uuid);
		source.sendSuccess(() -> Component.literal("Escavação forçada para o JNPC de " + jnpcName
				+ ": sai na próxima conta longe (volta ao mundo ou login; resultado no log)."
				+ last.map(text -> " Última escavação forçada: " + text + ".").orElse("")), false);
		return 1;
	}

	/**
	 * /ish debug event 10 &lt;jogador&gt;: força a Saudação na próxima aproximação de um jogador real ao
	 * JNPC no mundo, pulando a chance, os cooldowns e o limite da sessão (Greeting.force). Continuam valendo: o
	 * jogador ENTRAR no raio events.greeting_distance (quem já está perto precisa sair e voltar), o JNPC
	 * enxergá-lo, o jogador não estar agachado nem invisível e o JNPC estar livre (sem luta, comemoração...).
	 *
	 * <p>O resultado sai no log ("Greeting of JNPC ...") e, se houve saudação, no log do radar e no Diário.
	 * Usar o comando de novo mostra o último resultado (ou o motivo de não ter havido) e marca de novo.
	 *
	 * @param source   quem digitou
	 * @param jnpcName o nome do jogador do JNPC
	 * @return 1 se ficou marcado, 0 se não há JNPC no mundo com esse nome
	 */
	private static int debugGreeting(CommandSourceStack source, String jnpcName) {
		ServerPlayer online = source.getServer().getPlayerList().getPlayerByName(jnpcName);
		if (!(online instanceof JnpcPlayer jnpc)) {
			source.sendFailure(Component.literal("Nenhum JNPC no mundo chamado " + jnpcName + " (a Saudação só acontece ao vivo)."));
			return 0;
		}
		Optional<String> last = dev.imstillhere.event.Greeting.force(jnpc.getUUID());
		source.sendSuccess(() -> Component.literal("Saudação forçada para o JNPC de " + jnpcName
				+ ": vale para o próximo jogador que chegar a até " + ImStillHereConfig.EVENTS_GREETING_DISTANCE.get()
				+ " blocos (resultado no log)." + last.map(text -> " Último resultado: " + text + ".").orElse("")), false);
		return 1;
	}

	/**
	 * /ish debug event 9 &lt;jogador&gt;: força o Retorno triunfal na próxima chegada ao vivo à base,
	 * pulando a chance, o cooldown e as condições de boa exploração (TriumphantReturn.force). Continuam
	 * valendo: a chegada ao vivo depois de uma viagem para casa e um jogador real a até
	 * events.triumphant_return_witness_distance blocos. Vale também com o jogador online (ainda sem JNPC).
	 *
	 * <p>O resultado sai no log ("Triumphant return of ...") e, se houve comemoração, no log do radar e no
	 * Diário. Usar o comando de novo mostra o último resultado (ou o motivo de não ter havido) e marca de novo.
	 *
	 * @param source   quem digitou
	 * @param jnpcName o nome do jogador do JNPC
	 * @return 1 se ficou marcado, 0 se não há JNPC nem jogador com esse nome
	 */
	private static int debugTriumphantReturn(CommandSourceStack source, String jnpcName) {
		Optional<JnpcRecord> record = JnpcSavedData.get(source.getServer()).findByName(jnpcName);
		ServerPlayer online = source.getServer().getPlayerList().getPlayerByName(jnpcName);
		java.util.UUID uuid = record.map(JnpcRecord::uuid).orElse(online == null || online instanceof JnpcPlayer ? null : online.getUUID());
		if (uuid == null) {
			source.sendFailure(Component.literal("Nenhum JNPC nem jogador online chamado " + jnpcName + "."));
			return 0;
		}
		Optional<String> last = dev.imstillhere.event.TriumphantReturn.force(uuid);
		source.sendSuccess(() -> Component.literal("Retorno triunfal forçado para o JNPC de " + jnpcName
				+ ": vale para a próxima chegada ao vivo à base (com alguém perto; resultado no log)."
				+ last.map(text -> " Último resultado: " + text + ".").orElse("")), false);
		return 1;
	}

	/**
	 * /ish debug event 8 &lt;jogador&gt;: força a Ajuda do golem na primeira luta perto de uma vila da
	 * próxima conta longe do JNPC, pulando a chance, o cooldown e o teto (não conta para eles), com o registro
	 * do Diário (GolemHelpEvent.force). Continuam valendo as condições: uma vila conhecida da tag
	 * jnpc_golem_villages no raio do trabalho (ou, nas tarefas na base, uma vila de verdade) e uma luta no ponto
	 * de trabalho (fora da viagem, nunca contra dragão). Vale também com o jogador online (ainda sem JNPC).
	 *
	 * <p>O resultado sai no log ("Golem help for ...") e, se houve ajuda, no log do radar e no Diário. Usar o
	 * comando de novo depois da conta longe mostra o resultado da última ajuda forçada e marca de novo.
	 *
	 * @param source   quem digitou
	 * @param jnpcName o nome do jogador do JNPC
	 * @return 1 se ficou marcado, 0 se não há JNPC nem jogador com esse nome
	 */
	private static int debugGolemHelp(CommandSourceStack source, String jnpcName) {
		Optional<JnpcRecord> record = JnpcSavedData.get(source.getServer()).findByName(jnpcName);
		ServerPlayer online = source.getServer().getPlayerList().getPlayerByName(jnpcName);
		java.util.UUID uuid = record.map(JnpcRecord::uuid).orElse(online == null || online instanceof JnpcPlayer ? null : online.getUUID());
		if (uuid == null) {
			source.sendFailure(Component.literal("Nenhum JNPC nem jogador online chamado " + jnpcName + "."));
			return 0;
		}
		Optional<String> last = dev.imstillhere.event.GolemHelpEvent.force(source.getServer(), uuid, record);
		boolean far = record.isPresent() && record.get().farPos().isPresent();
		source.sendSuccess(() -> Component.literal("Ajuda do golem forçada para o JNPC de " + jnpcName
				+ (far ? ": vale para a sessão longe atual" : ": vale para a próxima saída para longe")
				+ " (primeira luta perto de vila; resultado no log)."
				+ last.map(text -> " Última ajuda forçada: " + text + ".").orElse("")), false);
		return 1;
	}

	/**
	 * /ish debug event 4 &lt;jogador&gt;: força o Acampamento na próxima noite da conta longe, pulando a
	 * chance, o cooldown e o teto (CampEvent.force). Continuam valendo as condições do lugar: tarefa
	 * expedição, trabalhando no lugar, dimensão com dia e noite e comida no inventário. O acampamento forçado
	 * não conta para o teto nem para o cooldown, mas deixa o registro para o Diário.
	 *
	 * <p>Com o JNPC já longe, vale para a sessão longe atual: a previsão do fim foi feita antes e não sabia do
	 * acampamento (a volta pode sair um pouco diferente da prevista; é só um teste). Com o JNPC no mundo,
	 * vale para a próxima saída para longe, que já o inclui na previsão. O resultado sai no log e no radar.
	 *
	 * @param source   quem digitou
	 * @param jnpcName o nome do jogador do JNPC
	 * @return 1 se ficou marcado, 0 se não há JNPC
	 */
	private static int debugCamp(CommandSourceStack source, String jnpcName) {
		Optional<JnpcRecord> record = JnpcSavedData.get(source.getServer()).findByName(jnpcName);
		if (record.isEmpty()) {
			source.sendFailure(Component.literal("Nenhum JNPC para " + jnpcName + "."));
			return 0;
		}
		dev.imstillhere.event.CampEvent.force(source.getServer(), record.get());
		boolean far = record.get().farPos().isPresent();
		source.sendSuccess(() -> Component.literal("Acampamento forçado para o JNPC de " + jnpcName + (far
				? ": vale para a sessão longe atual (na próxima noite de trabalho da expedição; resultado na volta, no log)."
				: ": vale para a próxima saída para longe (na próxima noite de trabalho da expedição; previsão no radar).")), false);
		return 1;
	}

	/**
	 * /ish debug event 3 &lt;jogador&gt;: o caminho completo do Mapa do tesouro (complemento), pulando a
	 * chance, o cooldown e o teto. Com o JNPC no mundo, o mapa sai na hora e o chat mostra o lugar, o
	 * tesouro, o tempo da busca e se ele era repetido. Com o JNPC longe (só dados), o .dat dele não está
	 * carregado: o mapa sai na próxima conta longe (volta ao mundo ou login), e o resultado vai para o log.
	 *
	 * @param source   quem digitou
	 * @param jnpcName o nome do jogador do JNPC
	 * @return 1 se deu certo (ou ficou marcado), 0 se não
	 */
	private static int debugTreasureMap(CommandSourceStack source, String jnpcName) {
		Optional<JnpcRecord> record = JnpcSavedData.get(source.getServer()).findByName(jnpcName);
		if (record.isEmpty()) {
			source.sendFailure(Component.literal("Nenhum JNPC para " + jnpcName + "."));
			return 0;
		}
		if (record.get().isFar()) {
			dev.imstillhere.event.TreasureMaps.forceNextFarRoll(record.get().uuid());
			source.sendSuccess(() -> Component.literal("JNPC de " + jnpcName + " está longe: o mapa sai na próxima conta longe com trabalho "
					+ "numa expedição a naufrágio ou ruína (quando ele voltar ao mundo ou o jogador entrar). Em casa, a marca espera a próxima expedição. Resultado no log."), false);
			return 1;
		}
		if (!(source.getServer().getPlayerList().getPlayer(record.get().uuid()) instanceof JnpcPlayer jnpc)) {
			source.sendFailure(Component.literal("Nenhum JNPC no mundo para " + jnpcName + "."));
			return 0;
		}
		Optional<dev.imstillhere.event.TreasureMaps.Delivery> delivery = dev.imstillhere.event.TreasureMaps.forceNow(jnpc, record.get());
		if (delivery.isEmpty()) {
			source.sendFailure(Component.literal(jnpcName + " não está numa expedição a naufrágio ou ruína do oceano."));
			return 0;
		}
		dev.imstillhere.event.TreasureMaps.Found found = delivery.get().found();
		String time = String.format(java.util.Locale.ROOT, "%.1f ms", found.millis());
		String place = dev.imstillhere.event.TreasureMaps.expeditionPlace(jnpc).map(pos -> pos.pos().toShortString()).orElse("?");
		if (found.treasure() == null) {
			source.sendFailure(Component.literal("Nenhum tesouro perto do lugar (" + place + "; busca de " + time + "). Nenhum mapa entregue."));
			return 0;
		}
		BlockPos treasure = found.treasure();
		source.sendSuccess(() -> Component.literal("Mapa do tesouro para " + jnpcName + ": lugar " + place + ", tesouro em X " + treasure.getX()
				+ ", Z " + treasure.getZ() + ", busca de " + time + (delivery.get().repeated() ? ", REPETIDO (entregue por ser teste)" : ", novo")
				+ ", " + delivery.get().items() + " item(ns) na bolsa."), false);
		return 1;
	}

	/**
	 * /ish debug journal (e /ish debug event 2): monta de novo o Diário de Expedição de quem
	 * digitou, pelo histórico gravado, e o entrega como no login (troca a edição mais alta ou dá um novo).
	 *
	 * @param source quem digitou
	 * @return 1 se o livro foi entregue, 0 se não
	 */
	private static int debugJournal(CommandSourceStack source) {
		ServerPlayer player = source.getPlayer();
		if (player == null || player instanceof JnpcPlayer) {
			source.sendFailure(Component.literal("Use este comando no jogo (o Diário é de quem digita)."));
			return 0;
		}
		if (player.getData(dev.imstillhere.data.ModAttachments.JOURNAL_HISTORY.get()).sessions().isEmpty()) {
			source.sendFailure(Component.literal("Nenhuma sessão de JNPC registrada ainda: saia do servidor por pelo menos "
					+ dev.imstillhere.config.ImStillHereConfig.EVENTS_JOURNAL_MIN_MINUTES.get() + " min e entre de novo."));
			return 0;
		}
		return dev.imstillhere.journal.JournalBook.deliver(player) ? 1 : 0;
	}

	/**
	 * /ish debug sos &lt;jogador&gt; meet: força um Pedido de Socorro da situação A no JNPC (ele precisa
	 * estar no mundo). A emboscada aparece quando um jogador real chegar à distância de revelação.
	 *
	 * @param context o contexto do comando
	 * @return 1 se deu certo, 0 se não
	 */
	private static int debugSosMeet(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		String name = StringArgumentType.getString(context, PLAYER_ARGUMENT);
		Optional<JnpcRecord> record = JnpcSavedData.get(source.getServer()).findByName(name);
		if (record.isEmpty()) {
			source.sendFailure(Component.literal("Nenhum JNPC para " + name + "."));
			return 0;
		}
		String why = dev.imstillhere.event.SosEvents.forceMeet(source.getServer(), record.get());
		if (why != null) {
			source.sendFailure(Component.literal("Pedido de Socorro não criado: " + why + "."));
			return 0;
		}
		source.sendSuccess(() -> Component.literal("Pedido de Socorro (encontro) criado para o JNPC de " + name
				+ ". A emboscada aparece quando alguém chegar a " + (int) dev.imstillhere.event.SosEvents.revealDistanceFor(source.getServer())
				+ " blocos."), true);
		return 1;
	}

	/**
	 * /ish debug sos &lt;jogador&gt; far [alvo]: força um Pedido de Socorro da situação B no JNPC (ele
	 * precisa estar longe, em dados), perto do alvo (ou de quem digitou).
	 *
	 * @param context    o contexto do comando
	 * @param targetName o nome do jogador escolhido, ou {@code null} para quem digitou
	 * @return 1 se deu certo, 0 se não
	 */
	private static int debugSosFar(CommandContext<CommandSourceStack> context, @Nullable String targetName) {
		CommandSourceStack source = context.getSource();
		String name = StringArgumentType.getString(context, PLAYER_ARGUMENT);
		Optional<JnpcRecord> record = JnpcSavedData.get(source.getServer()).findByName(name);
		if (record.isEmpty()) {
			source.sendFailure(Component.literal("Nenhum JNPC para " + name + "."));
			return 0;
		}
		ServerPlayer target = targetName != null ? source.getServer().getPlayerList().getPlayerByName(targetName) : source.getPlayer();
		if (target == null || target instanceof JnpcPlayer) {
			source.sendFailure(Component.literal("Alvo não encontrado (dê o nome de um jogador online)."));
			return 0;
		}
		String why = dev.imstillhere.event.SosEvents.startFar(source.getServer(), record.get(), target, true);
		if (why != null) {
			source.sendFailure(Component.literal("Pedido de Socorro não criado: " + why + "."));
			return 0;
		}
		source.sendSuccess(() -> Component.literal("Pedido de Socorro (longe) criado para o JNPC de " + name + " perto de "
				+ target.getScoreboardName() + "."), true);
		return 1;
	}

	/**
	 * Argumento "jogador" com sugestões do TAB: os nomes que têm JNPC registrado.
	 *
	 * @return o nó do argumento, para pendurar o resto do comando nele
	 */
	private static RequiredArgumentBuilder<CommandSourceStack, String> jnpcArgument() {
		return Commands.argument(PLAYER_ARGUMENT, StringArgumentType.word())
				.suggests((context, builder) -> SharedSuggestionProvider.suggest(
						JnpcSavedData.get(context.getSource().getServer()).all().stream().map(JnpcRecord::name),
						builder));
	}

	/**
	 * Acha o JNPC (no mundo) cujo jogador tem o nome digitado.
	 *
	 * @param source quem digitou (para avisar se não achar)
	 * @param name nome do jogador
	 * @return o JNPC, ou vazio (já com o aviso enviado)
	 */
	private static Optional<JnpcPlayer> findJnpc(CommandSourceStack source, String name) {
		Optional<JnpcRecord> record = JnpcSavedData.get(source.getServer()).findByName(name);
		if (record.isPresent() && source.getServer().getPlayerList().getPlayer(record.get().uuid()) instanceof JnpcPlayer jnpc) {
			return Optional.of(jnpc);
		}
		source.sendFailure(Component.literal("Nenhum JNPC no mundo para " + name + "."));
		return Optional.empty();
	}

	/**
	 * Executa /ish debug restart &lt;jogador&gt;: relê o livro To Do List do JNPC e recomeça da
	 * primeira linha, como se o jogador tivesse acabado de sair. Serve para testar tarefas (ex.: "seguir"
	 * com o alvo já online) sem precisar relogar o jogador.
	 *
	 * @param context contexto do comando
	 * @return 1 se o JNPC existe, 0 se não
	 */
	private static int debugRestart(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		Optional<JnpcPlayer> found = findJnpc(source, StringArgumentType.getString(context, PLAYER_ARGUMENT));
		if (found.isEmpty()) {
			return 0;
		}
		JnpcPlayer jnpc = found.get();
		JnpcBrain brain = new JnpcBrain(jnpc, ToDoListBook.readTasks(jnpc));
		jnpc.setBrain(brain);
		brain.resumeAt(0);
		// resumeAt só grava a linha quando ela muda; o cérebro novo começa em 0, então grava aqui.
		JnpcManager.saveTaskIndex(jnpc, brain.taskIndex());
		source.sendSuccess(() -> Component.literal(jnpc.getScoreboardName() + ": " + brain.describe()), false);
		return 1;
	}

	/**
	 * Executa /ish debug hunger &lt;jogador&gt; &lt;valor&gt;: muda a fome do JNPC na hora.
	 * Aceita valores abaixo do piso (hunger.starving_level), para testar; daí para baixo o piso
	 * passa a ser o valor novo (ver JnpcFoodData).
	 *
	 * @param context contexto do comando
	 * @return 1 se o JNPC existe, 0 se não
	 */
	private static int debugHunger(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		Optional<JnpcPlayer> found = findJnpc(source, StringArgumentType.getString(context, PLAYER_ARGUMENT));
		if (found.isEmpty()) {
			return 0;
		}
		int value = IntegerArgumentType.getInteger(context, VALUE_ARGUMENT);
		found.get().getFoodData().setFoodLevel(value);
		source.sendSuccess(() -> Component.literal(found.get().getScoreboardName() + ": fome agora é " + value + "."), true);
		return 1;
	}

	/**
	 * Executa /ish debug speed &lt;jogador&gt; &lt;fator&gt;: multiplica o gasto de fome por
	 * atividade e o relógio do "sem comida" (ex.: 120 faz 10 min virarem 5 s). Não é salvo.
	 *
	 * @param context contexto do comando
	 * @return 1 se o JNPC tem cérebro, 0 se não
	 */
	private static int debugSpeed(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		Optional<JnpcBrain> brain = findJnpc(source, StringArgumentType.getString(context, PLAYER_ARGUMENT)).map(JnpcPlayer::brain);
		if (brain.isEmpty()) {
			return 0;
		}
		double factor = DoubleArgumentType.getDouble(context, VALUE_ARGUMENT);
		brain.get().hunger().setSpeed(factor);
		source.sendSuccess(() -> Component.literal("Fome do JNPC " + factor + "x mais rápida."), true);
		return 1;
	}

	/**
	 * Executa /ish debug starve &lt;jogador&gt;: o JNPC entra no "sem comida" agora, mesmo
	 * com comida no inventário (testar a patrulha, a parada e a saída).
	 *
	 * @param context contexto do comando
	 * @return 1 se começou agora, 0 se o JNPC não existe ou já estava sem comida
	 */
	private static int debugStarve(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		Optional<JnpcBrain> brain = findJnpc(source, StringArgumentType.getString(context, PLAYER_ARGUMENT)).map(JnpcPlayer::brain);
		if (brain.isEmpty()) {
			return 0;
		}
		if (brain.get().hunger().isStarving()) {
			source.sendFailure(Component.literal("Esse JNPC já está sem comida."));
			return 0;
		}
		brain.get().hunger().startStarving(brain.get());
		source.sendSuccess(() -> Component.literal("JNPC sem comida: patrulha " + ImStillHereConfig.HUNGER_STARVING_PATROL_TIME.get()
				+ " min, para " + ImStillHereConfig.HUNGER_STARVING_IDLE_TIME.get() + " min e sai."), true);
		return 1;
	}

	/**
	 * /ish debug huntcheck &lt;jogador&gt;: lista os animais perto do JNPC e diz, para cada um, se
	 * ele pode ser caçado ou por que não (as regras do HuntRules). Só para testes: não caça nada.
	 *
	 * @param context o contexto do comando
	 * @return quantos animais foram listados
	 */
	private static int debugHuntCheck(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		Optional<JnpcPlayer> found = findJnpc(source, StringArgumentType.getString(context, PLAYER_ARGUMENT));
		if (found.isEmpty()) {
			return 0;
		}
		JnpcPlayer jnpc = found.get();
		// Mesmo raio da regra de cercado: os animais que o teste de saída alcançaria.
		int radius = ImStillHereConfig.PATROL_PEN_RADIUS.get();
		List<Animal> animals = jnpc.level().getEntitiesOfClass(Animal.class, jnpc.getBoundingBox().inflate(radius), Animal::isAlive);
		source.sendSuccess(() -> Component.literal(animals.size() + " animal(is) a até " + radius + " blocos de "
				+ jnpc.getScoreboardName() + ":"), false);
		for (Animal animal : animals) {
			String problem = HuntRules.problem(animal);
			String line = "- " + animal.getType().getDescription().getString() + " em " + animal.blockPosition().toShortString()
					+ ": " + (problem == null ? "pode caçar" : problem);
			source.sendSuccess(() -> Component.literal(line), false);
		}
		return animals.size();
	}

	/**
	 * Executa /ish debug bag &lt;jogador&gt;: mostra o que está na bolsa de expedição do JNPC.
	 *
	 * @param context contexto do comando
	 * @return quantas pilhas há na bolsa
	 */
	private static int debugBag(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		Optional<JnpcPlayer> found = findJnpc(source, StringArgumentType.getString(context, PLAYER_ARGUMENT));
		if (found.isEmpty()) {
			return 0;
		}
		ExpeditionBag bag = ExpeditionBag.of(found.get());
		source.sendSuccess(() -> Component.literal("Bolsa de " + found.get().getScoreboardName() + ": " + bag.items().size() + "/"
				+ ImStillHereConfig.GATHER_BAG_SLOTS.get() + " espaços, " + bag.totalItems() + " itens, " + bag.xp() + " de XP"), false);
		for (ItemStack stack : bag.items()) {
			source.sendSuccess(() -> Component.literal("- " + stack.getCount() + "x " + stack.getHoverName().getString()), false);
		}
		String chest = ToDoListBook.findExpeditionChest(found.get())
				.map(pos -> pos.pos().toShortString() + " (" + pos.dimension().location() + ")")
				.orElse("nenhum");
		source.sendSuccess(() -> Component.literal("Baú de Expedição: " + chest), false);
		List<String> notices = found.get().getData(ModAttachments.OWNER_NOTICES.get());
		source.sendSuccess(() -> Component.literal("Avisos guardados para o Jogador: " + notices.size()), false);
		for (String notice : notices) {
			source.sendSuccess(() -> Component.literal("- " + notice), false);
		}
		return bag.items().size();
	}

	/**
	 * Executa /ish debug depositfail &lt;jogador&gt;: o próximo depósito do JNPC no Baú de
	 * Expedição falha de propósito (uma vez), para testar o aviso ao jogador e a troca de tarefa sem
	 * precisar trancar ou quebrar o baú.
	 *
	 * @param context contexto do comando
	 * @return 1 se o JNPC existe, 0 se não
	 */
	private static int debugDepositFail(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		Optional<JnpcPlayer> found = findJnpc(source, StringArgumentType.getString(context, PLAYER_ARGUMENT));
		if (found.isEmpty() || found.get().brain() == null) {
			return 0;
		}
		found.get().brain().debugFailNextDeposit();
		source.sendSuccess(() -> Component.literal("O próximo depósito do JNPC de " + found.get().getScoreboardName() + " vai falhar."), true);
		return 1;
	}

	/**
	 * Executa /ish debug fillbag &lt;jogador&gt;: enche a bolsa do JNPC com pilhas de
	 * pedregulho e soma 50 de XP. Só para testar bolsa cheia, gravação e entrega (como um /give).
	 *
	 * @param context contexto do comando
	 * @return 1 se o JNPC existe, 0 se não
	 */
	private static int debugFillBag(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		Optional<JnpcPlayer> found = findJnpc(source, StringArgumentType.getString(context, PLAYER_ARGUMENT));
		if (found.isEmpty()) {
			return 0;
		}
		JnpcPlayer jnpc = found.get();
		for (int i = 0; i < ImStillHereConfig.GATHER_BAG_SLOTS.get(); i++) {
			ExpeditionBag.insert(jnpc, new ItemStack(Items.COBBLESTONE, Items.COBBLESTONE.getDefaultMaxStackSize()));
		}
		ExpeditionBag.addXp(jnpc, DEBUG_FILL_XP);
		ExpeditionBag bag = ExpeditionBag.of(jnpc);
		source.sendSuccess(() -> Component.literal("Bolsa cheia: " + bag.totalItems() + " itens, " + bag.xp() + " de XP."), true);
		return 1;
	}

	/**
	 * Executa /ish debug worktime &lt;jogador&gt; &lt;horas&gt;: muda o começo da sessão de trabalho
	 * do JNPC para N horas atrás (no relógio do mundo), para testar o rendimento decrescente sem esperar.
	 *
	 * @param context contexto do comando
	 * @return 1 se achou o JNPC
	 */
	private static int debugWorkTime(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		Optional<JnpcPlayer> found = findJnpc(source, StringArgumentType.getString(context, PLAYER_ARGUMENT));
		if (found.isEmpty()) {
			return 0;
		}
		JnpcPlayer jnpc = found.get();
		double hours = DoubleArgumentType.getDouble(context, VALUE_ARGUMENT);
		long now = source.getServer().overworld().getGameTime();
		// 72000 ticks por hora (20 por segundo x 3600). ARMADILHA (achada no teste de 2026-12-12): num mundo
		// novo, "agora - N horas" dá um número NEGATIVO, e antes ele era cortado para 1 (o começo do mundo),
		// então 9 h viravam a idade do mundo. Um começo negativo é válido: WorkPace.sessionTicks só faz
		// "agora - começo". Só o 0 é proibido, porque quer dizer "sem sessão".
		long start = now - (long) (hours * 72000.0);
		jnpc.setData(ModAttachments.WORK_SESSION_START.get(), start == 0L ? -1L : start);
		int percent = WorkPace.percentOfPlayer(jnpc, now);
		source.sendSuccess(() -> Component.literal(String.format(java.util.Locale.ROOT,
				"Sessão de %s: %.1f h; ritmo agora %d%% de um jogador.", jnpc.getScoreboardName(), hours, percent)), true);
		return 1;
	}

	/**
	 * Executa /ish debug bagitem &lt;jogador&gt; "&lt;item&gt;" &lt;quantidade&gt;: põe itens na
	 * bolsa do JNPC (o JNPC não pega nada do chão, então este é o jeito de preparar um teste, como
	 * completar as mudas para o replantio de uma árvore 2x2). O id do item vai entre aspas por causa do
	 * ":". O que não couber fica de fora (avisado).
	 *
	 * @param context contexto do comando
	 * @return 1 se pôs algo
	 */
	private static int debugBagItem(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		Optional<JnpcPlayer> found = findJnpc(source, StringArgumentType.getString(context, PLAYER_ARGUMENT));
		if (found.isEmpty()) {
			return 0;
		}
		String id = StringArgumentType.getString(context, ITEM_ARGUMENT);
		ResourceLocation key = ResourceLocation.tryParse(id);
		Optional<Item> item = key == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(key);
		if (item.isEmpty() || item.get() == Items.AIR) {
			source.sendFailure(Component.literal("Item desconhecido: " + id + "."));
			return 0;
		}
		int count = IntegerArgumentType.getInteger(context, COUNT_ARGUMENT);
		ItemStack stack = new ItemStack(item.get(), Math.min(count, item.get().getDefaultMaxStackSize()));
		int asked = stack.getCount();
		ExpeditionBag.insert(found.get(), stack); // insert diminui a pilha pelo que coube
		int added = asked - stack.getCount();
		source.sendSuccess(() -> Component.literal(added + "x " + id + " na bolsa de " + found.get().getScoreboardName() + "."), true);
		return added > 0 ? 1 : 0;
	}

	/**
	 * Executa /ish debug packitem &lt;jogador&gt; &lt;espaço&gt; "&lt;item&gt;" &lt;quantidade&gt;: põe itens
	 * dentro do item com inventário (uma mochila de outro mod) que está num espaço do inventário. Usa a
	 * mesma capability que o JNPC usa para comer de dentro da mochila (ContainerFood), então serve para
	 * preparar o teste sem abrir a mochila na mão. Mochilas como a Sophisticated Backpacks guardam o
	 * conteúdo fora do item, por isso o /give não basta.
	 *
	 * @param context contexto do comando
	 * @return 1 se pôs algo
	 * @throws CommandSyntaxException se o jogador não estiver online
	 */
	private static int debugPackItem(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		CommandSourceStack source = context.getSource();
		ServerPlayer player = EntityArgument.getPlayer(context, PLAYER_ARGUMENT);
		int slot = IntegerArgumentType.getInteger(context, SLOT_ARGUMENT);
		String id = StringArgumentType.getString(context, ITEM_ARGUMENT);
		ResourceLocation key = ResourceLocation.tryParse(id);
		Optional<Item> item = key == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(key);
		if (item.isEmpty() || item.get() == Items.AIR) {
			source.sendFailure(Component.literal("Item desconhecido: " + id + "."));
			return 0;
		}
		if (player.getInventory().getItem(slot).isEmpty()) {
			source.sendFailure(Component.literal("O espaço " + slot + " está vazio."));
			return 0;
		}
		// Capability de item pedida à própria pilha do inventário (1.21.1): ver o cabeçalho do ContainerFood.
		net.neoforged.neoforge.items.IItemHandler handler = player.getInventory().getItem(slot)
				.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM);
		if (handler == null) {
			source.sendFailure(Component.literal("O item do espaço " + slot + " não tem inventário."));
			return 0;
		}
		int count = IntegerArgumentType.getInteger(context, COUNT_ARGUMENT);
		// insertItemStacked completa primeiro as pilhas iguais e devolve o que NÃO coube (a sobra).
		ItemStack rest = net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(handler,
				new ItemStack(item.get(), count), false);
		int added = count - rest.getCount();
		// O número de espaços ajuda a ver uma mochila nunca aberta (0 espaços: o armazenamento ainda não existe).
		int size = handler.getSlots();
		source.sendSuccess(() -> Component.literal(added + "x " + id + " dentro do item do espaço " + slot + " de "
				+ player.getScoreboardName() + " (o item tem " + size + " espaço(s))."), true);
		return added > 0 ? 1 : 0;
	}

	/**
	 * Executa /ish debug pillarblocks &lt;jogador&gt;: põe DEBUG_PILLAR_BLOCKS de terra na bolsa
	 * do JNPC, para testar a torre de blocos (etapa 9e) sem esperar ele juntar terra.
	 *
	 * @param context contexto do comando
	 * @return 1 se achou o JNPC
	 */
	private static int debugPillarBlocks(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		Optional<JnpcPlayer> found = findJnpc(source, StringArgumentType.getString(context, PLAYER_ARGUMENT));
		if (found.isEmpty()) {
			return 0;
		}
		ItemStack dirt = new ItemStack(Items.DIRT, DEBUG_PILLAR_BLOCKS);
		ExpeditionBag.insert(found.get(), dirt);
		int added = DEBUG_PILLAR_BLOCKS - dirt.getCount();
		source.sendSuccess(() -> Component.literal(added + " de terra na bolsa (blocos de torre)."), true);
		return 1;
	}

	/**
	 * Executa /ish debug overflow &lt;jogador&gt;: cria um baú de sobra perto de um jogador
	 * real, com pilhas de pedregulho, para testar as regras do baú (só o jogador abre primeiro, ninguém
	 * quebra, some quando esvazia).
	 *
	 * @param context contexto do comando
	 * @return 1 se criou ao menos um baú
	 * @throws CommandSyntaxException se o jogador não estiver online
	 */
	private static int debugOverflow(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = EntityArgument.getPlayer(context, PLAYER_ARGUMENT);
		List<ItemStack> stacks = new ArrayList<>();
		for (int i = 0; i < DEBUG_OVERFLOW_STACKS; i++) {
			stacks.add(new ItemStack(Items.COBBLESTONE, Items.COBBLESTONE.getDefaultMaxStackSize()));
		}
		List<BlockPos> chests = OverflowChests.place(player, stacks);
		context.getSource().sendSuccess(() -> Component.literal(chests.isEmpty()
				? "Sem lugar livre: as pilhas caíram aos pés de " + player.getScoreboardName() + "."
				: "Baú de sobra criado em " + chests.getFirst().toShortString() + "."), true);
		return chests.isEmpty() ? 0 : 1;
	}

	/**
	 * As ferramentas de teste: o item do jogo e o nome que ganha. São itens comuns (sem item novo no mod),
	 * só com três componentes a mais: nome, Eficiência V e "inquebrável".
	 */
	private static final List<Item> DEBUG_TOOLS = List.of(Items.IRON_PICKAXE, Items.IRON_AXE, Items.IRON_SHOVEL,
			Items.IRON_HOE, Items.SHEARS);

	/** O começo do nome das ferramentas de teste (é por ele que finite/infinite as reconhece). */
	private static final String DEBUG_TOOL_PREFIX = "Debug ";

	/** Nível de Eficiência das ferramentas de teste (o mesmo do machado usado nos testes até agora). */
	private static final int DEBUG_TOOL_EFFICIENCY = 5;

	/**
	 * Executa /ish debug tools &lt;jogador&gt;: dá ao jogador (ou ao JNPC) as ferramentas de teste.
	 *
	 * <p>COMPONENTES: desde a 1.20.5, um item guarda suas propriedades em "componentes" (nome, dano,
	 * encantamentos...). {@code UNBREAKABLE} faz o item nunca perder durabilidade (o jogo deixa de contar
	 * o desgaste, e {@code isDamageableItem} passa a dizer "não"). Como o mod sempre pergunta
	 * {@code isDamageableItem} antes de gastar ou punir durabilidade, a ferramenta vale em tudo.
	 *
	 * <p>O encantamento vem do registro do servidor (os encantamentos são dados, podem vir de datapack),
	 * por isso o {@code lookupOrThrow}.
	 *
	 * @param context contexto do comando
	 * @return quantas ferramentas foram entregues
	 * @throws CommandSyntaxException se o jogador não estiver online
	 */
	private static int debugTools(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = EntityArgument.getPlayer(context, PLAYER_ARGUMENT);
		Holder<Enchantment> efficiency = player.level().registryAccess()
				.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.EFFICIENCY);
		int given = 0;
		for (Item item : DEBUG_TOOLS) {
			ItemStack stack = new ItemStack(item);
			stack.set(DataComponents.CUSTOM_NAME, Component.literal(DEBUG_TOOL_PREFIX + debugToolName(item)));
			stack.set(DataComponents.UNBREAKABLE, new net.minecraft.world.item.component.Unbreakable(true)); // true: mostra "Inquebrável" na dica
			stack.enchant(efficiency, DEBUG_TOOL_EFFICIENCY);
			// Inventário cheio: o que não coube cai no chão, aos pés do jogador (como o /give).
			if (!player.getInventory().add(stack)) {
				player.drop(stack, false);
			}
			given++;
		}
		int count = given;
		context.getSource().sendSuccess(() -> Component.literal(count + " ferramentas Debug entregues a "
				+ player.getScoreboardName() + " (inquebráveis)."), true);
		return count;
	}

	/**
	 * O nome em inglês da ferramenta (Pickaxe, Axe...), tirado do id do item: "iron_pickaxe" vira
	 * "Pickaxe" e "shears" vira "Shears".
	 *
	 * @param item o item
	 * @return o nome
	 */
	private static String debugToolName(Item item) {
		String path = BuiltInRegistries.ITEM.getKey(item).getPath();
		String last = path.substring(path.lastIndexOf('_') + 1);
		return Character.toUpperCase(last.charAt(0)) + last.substring(1);
	}

	/**
	 * Executa /ish debug tools &lt;jogador&gt; finite|infinite: tira ou devolve o "inquebrável" das
	 * ferramentas Debug do inventário (reconhecidas pelo nome). Use "finite" para testar algo que dependa
	 * da durabilidade (desgaste, ferramenta quase quebrada, punição da morte) e "infinite" para voltar.
	 *
	 * @param context     contexto do comando
	 * @param unbreakable {@code true} = inquebráveis; {@code false} = gastam como qualquer ferramenta
	 * @return quantas ferramentas mudaram
	 * @throws CommandSyntaxException se o jogador não estiver online
	 */
	private static int debugToolsUnbreakable(CommandContext<CommandSourceStack> context, boolean unbreakable)
			throws CommandSyntaxException {
		ServerPlayer player = EntityArgument.getPlayer(context, PLAYER_ARGUMENT);
		int changed = 0;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			Component name = stack.get(DataComponents.CUSTOM_NAME);
			if (name == null || !name.getString().startsWith(DEBUG_TOOL_PREFIX)) {
				continue;
			}
			if (unbreakable) {
				stack.set(DataComponents.UNBREAKABLE, new net.minecraft.world.item.component.Unbreakable(true)); // true: mostra "Inquebrável" na dica
			} else {
				stack.remove(DataComponents.UNBREAKABLE);
			}
			changed++;
		}
		int count = changed;
		context.getSource().sendSuccess(() -> Component.literal(count + " ferramenta(s) Debug de " + player.getScoreboardName()
				+ (unbreakable ? " agora inquebráveis." : " agora gastam durabilidade.")), true);
		return count;
	}

	/**
	 * Executa /ish debug sleep &lt;jogador&gt; &lt;x y z&gt; (teste da Fase 5, etapa 6): o jogador
	 * real deita na cama da posição, pelo mesmo método do clique na cama ({@code startSleepInBed}), com
	 * todas as conferências do jogo (noite, monstros perto, distância). Serve para testar pelo console que
	 * o JNPC não impede a noite de passar.
	 *
	 * @param context contexto do comando
	 * @return 1 se o jogador deitou, 0 se o jogo recusou (motivo na resposta)
	 * @throws CommandSyntaxException se o jogador não estiver online ou a posição não estiver carregada
	 */
	private static int debugSleep(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = EntityArgument.getPlayer(context, PLAYER_ARGUMENT);
		BlockPos bed = BlockPosArgument.getLoadedBlockPos(context, player.serverLevel(), POSITION_ARGUMENT);
		// Either: "um ou outro". Esquerda = o motivo da recusa (não é noite, monstros perto...); direita = deitou.
		var result = player.startSleepInBed(bed);
		if (result.left().isPresent()) {
			context.getSource().sendFailure(Component.literal("O jogo recusou: " + result.left().get() + "."));
			return 0;
		}
		context.getSource().sendSuccess(() -> Component.literal(player.getScoreboardName() + " deitou na cama em "
				+ bed.toShortString() + "."), true);
		return 1;
	}

	/**
	 * Executa /ish debug tp &lt;jogador&gt; (&lt;x y z&gt; | here): põe o JNPC no lugar, na
	 * dimensão de quem digitou. Antes, desfaz a torre e a escada caracol (blocos de volta) e larga a
	 * luta, a fuga e o caminho, para ele recomeçar a tarefa dali. Só para JNPCs no mundo (um JNPC
	 * "longe" é só dados: chegue perto dele primeiro).
	 *
	 * <p>snapTo (e não teleportTo): o teleporte de jogador espera a confirmação de um cliente, que o
	 * JNPC não tem (o mesmo motivo da PillarClimb ao pôr o JNPC no chão).
	 *
	 * @param context contexto do comando
	 * @param target  para onde (centro do bloco, ou a posição de quem digitou)
	 * @return 1 se moveu, 0 se não
	 */
	private static int debugTp(CommandContext<CommandSourceStack> context, Vec3 target) {
		CommandSourceStack source = context.getSource();
		Optional<JnpcPlayer> found = findJnpc(source, StringArgumentType.getString(context, PLAYER_ARGUMENT));
		if (found.isEmpty()) {
			return 0;
		}
		JnpcPlayer jnpc = found.get();
		if (jnpc.level() != source.getLevel()) {
			source.sendFailure(Component.literal(jnpc.getScoreboardName() + " está em outra dimensão (" + jnpc.level().dimension().location() + ")."));
			return 0;
		}
		JnpcBrain brain = jnpc.brain();
		if (brain != null) {
			brain.pillar().abort("teleporte de debug");
			brain.spiral().abort("teleporte de debug");
			brain.combat().clear();
			brain.navigator().stop();
		}
		jnpc.moveTo(target.x, target.y, target.z);
		jnpc.setDeltaMovement(Vec3.ZERO);
		jnpc.resetFallDistance();
		source.sendSuccess(() -> Component.literal(jnpc.getScoreboardName() + " trazido para "
				+ BlockPos.containing(target).toShortString() + "."), true);
		return 1;
	}

	/**
	 * Executa /ish debug walk &lt;jogador&gt; &lt;x y z&gt;: calcula um caminho e faz o JNPC
	 * andar até o bloco. Serve para testar a física e o caminho sem depender do livro.
	 *
	 * @param context contexto do comando
	 * @return 1 se achou caminho, 0 se não
	 * @throws CommandSyntaxException se a posição estiver num chunk não carregado
	 */
	private static int debugWalk(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		CommandSourceStack source = context.getSource();
		BlockPos target = BlockPosArgument.getLoadedBlockPos(context, POSITION_ARGUMENT);
		Optional<JnpcPlayer> jnpc = findJnpc(source, StringArgumentType.getString(context, PLAYER_ARGUMENT));
		if (jnpc.isEmpty()) {
			return 0;
		}
		// Precisão 1: chegar a até 1 bloco do destino já conta.
		if (!jnpc.get().navigator().moveTo(target, 1, false)) {
			source.sendFailure(Component.literal("Sem caminho até " + target.toShortString() + "."));
			return 0;
		}
		source.sendSuccess(() -> Component.literal(jnpc.get().getScoreboardName() + " andando até " + target.toShortString() + "."), false);
		return 1;
	}

	/**
	 * Executa /ish debug break &lt;jogador&gt; &lt;x y z&gt;: o JNPC quebra um bloco ao
	 * alcance do braço, pelo mesmo caminho de um jogador (BlockBreaker). O resultado final (quebrou,
	 * falhou e por quê) vai para o log do servidor, porque a quebra leva vários ticks.
	 *
	 * @param context contexto do comando
	 * @return 1 se começou, 0 se não
	 * @throws CommandSyntaxException se a posição estiver num chunk não carregado
	 */
	private static int debugBreak(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		CommandSourceStack source = context.getSource();
		Optional<JnpcPlayer> found = findJnpc(source, StringArgumentType.getString(context, PLAYER_ARGUMENT));
		if (found.isEmpty() || found.get().brain() == null) {
			return 0;
		}
		JnpcPlayer jnpc = found.get();
		// A posição é lida na dimensão do JNPC (o console sempre "está" no Overworld).
		BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, jnpc.serverLevel(), POSITION_ARGUMENT);
		String blockName = jnpc.level().getBlockState(pos).getBlock().getName().getString();
		String problem = jnpc.brain().debugBreak(pos);
		if (problem != null) {
			source.sendFailure(Component.literal("Não dá para quebrar " + blockName + ": " + problem + "."));
			return 0;
		}
		source.sendSuccess(() -> Component.literal("JNPC de " + jnpc.getScoreboardName() + " quebrando " + blockName
				+ " em " + pos.toShortString() + " (resultado no log)."), false);
		return 1;
	}

	/**
	 * Executa /ish debug setchest &lt;jogador&gt; &lt;x y z&gt;: grava o Baú de Expedição no
	 * To Do List do jogador (online ou JNPC), sem o Shift + botão direito, que precisa de alguém
	 * jogando. Confere se o bloco serve para guardar coisas (ExpeditionChest.storageProblem), mas não
	 * a tranca nem a proteção da área: o JNPC confere essas na hora do depósito.
	 *
	 * <p>O JNPC também está na lista de jogadores do servidor, então getPlayerByName acha os dois.
	 *
	 * @param context contexto do comando
	 * @return 1 se gravou, 0 se não
	 * @throws CommandSyntaxException se a posição estiver num chunk não carregado
	 */
	private static int debugSetChest(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		CommandSourceStack source = context.getSource();
		String name = StringArgumentType.getString(context, PLAYER_ARGUMENT);
		ServerPlayer player = source.getServer().getPlayerList().getPlayerByName(name);
		if (player == null) {
			source.sendFailure(Component.literal("Nenhum jogador ou JNPC online com o nome " + name + "."));
			return 0;
		}
		Optional<ItemStack> book = ToDoListBook.findOwnedBook(player);
		if (book.isEmpty()) {
			source.sendFailure(Component.literal(name + " não tem um To Do List próprio no inventário."));
			return 0;
		}
		// A posição é lida na dimensão do jogador (o console sempre "está" no Overworld).
		ServerLevel level = player.serverLevel();
		BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, level, POSITION_ARGUMENT);
		String problem = ExpeditionChest.storageProblem(level, pos);
		if (problem != null) {
			source.sendFailure(Component.literal("Não dá para usar " + pos.toShortString() + ": " + problem + "."));
			return 0;
		}
		ToDoListBook.setExpeditionChest(book.get(), GlobalPos.of(level.dimension(), pos.immutable()));
		source.sendSuccess(() -> Component.literal("Baú de Expedição de " + name + " gravado no livro: " + pos.toShortString() + "."), true);
		return 1;
	}

	/**
	 * Executa /ish debug farclock &lt;jogador&gt; &lt;minutos&gt; (teste da Fase 4, etapa 2): adianta o
	 * relógio de um JNPC "longe", como se ele estivesse longe há mais {@code minutos} minutos. Muda só
	 * a ficha (o começo da sessão e o fim previsto andam para trás); o cálculo de verdade acontece
	 * quando ele volta, quando o jogador entra ou quando a hora do fim chega.
	 *
	 * @param context o contexto do comando
	 * @return 1 se adiantou, 0 se o JNPC não está longe
	 */
	private static int debugFarClock(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		String name = StringArgumentType.getString(context, PLAYER_ARGUMENT);
		double minutes = DoubleArgumentType.getDouble(context, VALUE_ARGUMENT);
		JnpcSavedData data = JnpcSavedData.get(source.getServer());
		Optional<JnpcRecord> record = data.findByName(name);
		if (record.isEmpty() || !record.get().isFar()) {
			source.sendFailure(Component.literal("O JNPC de " + name + " não está longe (só dados)."));
			return 0;
		}
		long shift = (long) (minutes * 1200.0); // 1200 ticks = 1 minuto
		JnpcRecord far = record.get();
		// ARMADILHA: num mundo novo o relógio do mundo é pequeno e a conta pode ficar negativa; o fim
		// previsto fica em 1 (já passou) para não virar 0, que quer dizer "sem fim previsto".
		long endsAt = far.farEndsAt() > 0L ? Math.max(1L, far.farEndsAt() - shift) : 0L;
		// O fim do intervalo da caça (etapa 6b) também é um tick do relógio do mundo: anda junto, senão a
		// caça longe "esperaria" o intervalo de novo depois do adiantamento.
		long huntReadyAt = far.huntReadyAt() > 0L ? Math.max(1L, far.huntReadyAt() - shift) : 0L;
		long newFarSince = far.farSince() - shift;
		data.put(far.withFar(far.farPos().orElseThrow(), newFarSince).withFarEndsAt(endsAt).withHuntReadyAt(huntReadyAt));
		// Fase 6, fechamento (achado no teste): as permissões gravadas desta sessão longe (acampamento, Ajuda do
		// golem e tempestade) são procuradas pelo farSince da ficha. Sem levá-las junto, a conta da volta não as
		// achava: a tempestade já contada no teto sumia da conta e do Diário, e o acampamento e o golem eram
		// decididos de novo. Só a chave muda; as janelas (relógio do mundo) ficam onde estavam.
		rekeyFarGates(source.getServer(), far.uuid(), far.farSince(), newFarSince);
		source.sendSuccess(() -> Component.literal("Relógio longe de " + name + " adiantado em " + minutes + " min."), true);
		return 1;
	}

	/**
	 * Muda a sessão longe a que valem as permissões gravadas de um JNPC (acampamento, Ajuda do golem e
	 * tempestade), de {@code oldFarSince} para {@code newFarSince}. Usado só pelo {@link #debugFarClock}, que
	 * muda o farSince da ficha. Uma permissão de outra sessão longe (ou o "forçado" esperando, PENDING) fica
	 * como está.
	 *
	 * @param server      o servidor
	 * @param uuid        o UUID do jogador do JNPC
	 * @param oldFarSince o farSince antigo da ficha
	 * @param newFarSince o farSince novo
	 */
	private static void rekeyFarGates(MinecraftServer server, java.util.UUID uuid, long oldFarSince, long newFarSince) {
		dev.imstillhere.data.EventSavedData events = dev.imstillhere.data.EventSavedData.get(server);
		events.camp(uuid).filter(gate -> gate.farSince() == oldFarSince).ifPresent(gate -> events.putCamp(uuid,
				new dev.imstillhere.data.CampGate(newFarSince, gate.allowed(), gate.forced(), gate.windowStart(), gate.windowEnd())));
		events.golem(uuid).filter(gate -> gate.farSince() == oldFarSince).ifPresent(gate -> events.putGolem(uuid,
				new dev.imstillhere.data.GolemGate(newFarSince, gate.allowed(), gate.forced(), gate.village(), gate.realVillage(),
						gate.predicted())));
		events.storm(uuid).filter(gate -> gate.farSince() == oldFarSince).ifPresent(gate -> events.putStorm(uuid,
				new dev.imstillhere.data.StormGate(gate.session(), newFarSince, gate.arrivalTick(), gate.snow(), gate.rolledUntil(),
						gate.windowStart(), gate.windowEnd(), gate.forced(), gate.recorded())));
	}

	/**
	 * Executa /ish debug risk &lt;jogador&gt; (teste da Fase 4, etapa 3): mostra o perigo da área
	 * da tarefa. JNPC no mundo: calcula agora (DangerScanner), sem gravar nada. JNPC longe ou viajando:
	 * mostra o perfil gravado na ficha quando ele saiu do mundo.
	 *
	 * @param context o contexto do comando
	 * @return 1 se mostrou um perfil, 0 se não há JNPC com esse nome
	 */
	private static int debugRisk(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		String name = StringArgumentType.getString(context, PLAYER_ARGUMENT);
		Optional<JnpcRecord> record = JnpcSavedData.get(source.getServer()).findByName(name);
		if (record.isEmpty()) {
			source.sendFailure(Component.literal("Não há JNPC de " + name + "."));
			return 0;
		}
		DangerProfile profile;
		String header;
		if (source.getServer().getPlayerList().getPlayer(record.get().uuid()) instanceof JnpcPlayer jnpc) {
			DangerScanner.Area area = DangerScanner.areaOf(jnpc, record.get().taskIndex());
			profile = DangerScanner.scan(jnpc, record.get().taskIndex());
			header = "Perigo calculado agora (" + area.what() + ", raio " + area.radius() + " em volta de "
					+ area.center().toShortString() + (area.surface() ? ", perto da superfície" : ", cubo inteiro") + "):";
			// Estruturas que o chunk do centro guarda (ajuda a conferir a área de dragão).
			java.util.List<String> structures = new java.util.ArrayList<>();
			net.minecraft.core.Registry<net.minecraft.world.level.levelgen.structure.Structure> registry =
					area.level().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
			for (net.minecraft.world.level.levelgen.structure.StructureStart start : area.level().structureManager()
					.startsForStructure(new net.minecraft.world.level.ChunkPos(area.center()), structure -> true)) {
				structures.add(registry.getKey(start.getStructure()) + " " + start.getBoundingBox());
			}
			String structureText = structures.isEmpty() ? "nenhuma" : String.join("; ", structures);
			source.sendSuccess(() -> Component.literal("  estruturas no chunk do centro: " + structureText), false);
		} else {
			profile = record.get().danger();
			header = "Perigo gravado na ficha quando o JNPC saiu do mundo:";
		}
		source.sendSuccess(() -> Component.literal(header), false);
		if (!profile.isKnown()) {
			source.sendSuccess(() -> Component.literal("  desconhecido (nenhum lugar da área estava carregado)"), false);
			return 1;
		}
		source.sendSuccess(() -> Component.literal("  " + profile.spots() + " lugares; chance por tentativa: dia "
				+ DangerProfile.percent(profile.total(false)) + ", noite " + DangerProfile.percent(profile.total(true))), false);
		if (profile.entries().isEmpty()) {
			source.sendSuccess(() -> Component.literal("  nenhum monstro pode aparecer aqui"), false);
		}
		if (profile.dragonShare() > 0.0F) {
			source.sendSuccess(() -> Component.literal("  área de dragão: " + DangerProfile.percent(profile.dragonShare())
					+ " dos lugares " + profile.dragonAreas().keySet() + " (lutas contra dragão longe, risk.dragon_encounters_per_hour)"), false);
		}
		for (DangerProfile.Entry entry : profile.entries()) {
			source.sendSuccess(() -> Component.literal("  " + entry.mob() + ": dia " + DangerProfile.percent(entry.day())
					+ ", noite " + DangerProfile.percent(entry.night())
					+ String.format(java.util.Locale.ROOT, ", grupo de %.1f", entry.group())), false);
		}
		return 1;
	}

	/**
	 * Executa /ish debug combat &lt;jogador&gt; &lt;minutos&gt; (teste da Fase 4, etapa 4): com o JNPC
	 * no mundo, calcula o perigo da área agora e simula {@code minutos} minutos longe (fome, comida e
	 * lutas esperadas), começando agora, SEM mudar nada no JNPC nem na ficha. Serve para nivelar os
	 * números da área {@code risk}. Os drops não são sorteados (só no cálculo de verdade).
	 *
	 * @param context o contexto do comando
	 * @param unknown {@code true} para simular "terras desconhecidas" (perigo desconhecido)
	 * @return 1 se simulou, 0 se o JNPC não está no mundo
	 */
	private static int debugCombat(CommandContext<CommandSourceStack> context, boolean unknown) {
		CommandSourceStack source = context.getSource();
		String name = StringArgumentType.getString(context, PLAYER_ARGUMENT);
		double minutes = DoubleArgumentType.getDouble(context, VALUE_ARGUMENT);
		Optional<JnpcRecord> record = JnpcSavedData.get(source.getServer()).findByName(name);
		if (record.isEmpty() || !(source.getServer().getPlayerList().getPlayer(record.get().uuid()) instanceof JnpcPlayer jnpc)) {
			source.sendFailure(Component.literal("O JNPC de " + name + " não está no mundo."));
			return 0;
		}
		long now = source.getServer().overworld().getGameTime();
		// Uma ficha "de mentira" como se ele saísse agora: mesma conta da saída para longe.
		JnpcRecord far = record.get().withFar(net.minecraft.core.GlobalPos.of(jnpc.level().dimension(), jnpc.blockPosition()), now)
				.withDanger(unknown ? DangerProfile.UNKNOWN : DangerScanner.scan(jnpc, record.get().taskIndex()));
		FarClock.Result result = FarClock.simulate(jnpc, far, (long) (minutes * 1200.0), jnpc.level().getDayTime());
		FarCombat.Summary fights = result.fights();
		source.sendSuccess(() -> Component.literal(String.format(java.util.Locale.ROOT,
				"Simulação de %.0f min de %s (perigo: %s): %d min calculados, vida %.1f, fome %d, comeu %d, fim: %s",
				minutes, name, fights.unknown() || !far.danger().isKnown() ? "terras desconhecidas" : "conhecido", result.simulatedTicks() / 1200L,
				result.health(), result.food(), result.totalEaten(), result.end())), false);
		source.sendSuccess(() -> Component.literal(String.format(java.util.Locale.ROOT,
				"  %d luta(s), %.1f de dano tomado, %d golpe(s) da arma, %d tiro(s) de arco ou besta, desgaste de %d em cada peça de armadura, %d de XP",
				fights.fights(), fights.damage(), fights.attacks(), fights.shots(), fights.armorWear(), fights.xp())), false);
		source.sendSuccess(() -> Component.literal("  derrotados: " + fights.kills()
				+ (fights.dragons().isEmpty() ? "" : "; dragões derrotados (por estrutura): " + fights.dragons())
				+ (fights.killer() != null ? "; teria morrido para " + fights.killer() : "")), false);
		if (!fights.specials().isEmpty()) {
			source.sendSuccess(() -> Component.literal("  Apotheosis (elites e invasores): " + fights.specials()), false);
		}
		// Números de UMA luta contra cada monstro, com a arma e a armadura de agora. Não dependem do
		// sorteio: servem para comparar equipamentos (troque um item e rode de novo).
		FarCombat.Plan plan = FarCombat.plan(jnpc, far, jnpc.level().getDayTime());
		if (plan != null) {
			for (FarCombat.Foe foe : plan.foes()) {
				source.sendSuccess(() -> Component.literal(String.format(java.util.Locale.ROOT,
						"  por luta contra %s: %d golpe(s), %.1f de dano tomado, desgaste %d por peça",
						foe.id(), foe.attacks(), foe.damage(), foe.armorWear())), false);
			}
			String apotheosis = plan.describeApotheosis();
			if (!apotheosis.isEmpty()) {
				source.sendSuccess(() -> Component.literal("  " + apotheosis), false);
			}
			String dragons = plan.describeDragons();
			if (!dragons.isEmpty()) {
				source.sendSuccess(() -> Component.literal("  " + dragons), false);
			}
		}
		return 1;
	}

	/**
	 * Executa /ish debug places &lt;jogador&gt; (Fase 5): os lugares desbloqueados para expedições
	 * (bioma ou estrutura, onde, perigo, dificuldade, recompensa, blocos, animais e baús) e a expedição em
	 * curso, e o tamanho do catálogo do mundo (terras desconhecidas). Lê o .dat de quem estiver no
	 * servidor (o jogador real ou o JNPC dele, no mundo).
	 *
	 * @param context contexto do comando
	 * @return 1 se achou o jogador, 0 se não
	 */
	private static int debugPlaces(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		String name = StringArgumentType.getString(context, PLAYER_ARGUMENT);
		ServerPlayer player = source.getServer().getPlayerList().getPlayerByName(name);
		if (player == null) {
			source.sendFailure(Component.literal(name + " não está no servidor (nem o JNPC dele no mundo)."));
			return 0;
		}
		java.util.List<dev.imstillhere.data.ExpeditionPlace> places = dev.imstillhere.jnpc.ExpeditionPlaces.all(player);
		source.sendSuccess(() -> Component.literal(name + ": " + places.size() + " lugar(es) desbloqueado(s) para expedições"), false);
		for (dev.imstillhere.data.ExpeditionPlace place : places) {
			source.sendSuccess(() -> Component.literal(String.format(java.util.Locale.ROOT, "  %s %s em %s: %s; %d tipo(s) de bloco, %d tipo(s) de animal, baús %s, blocos suspeitos %s",
					place.kind(), dev.imstillhere.jnpc.ExpeditionPlaces.describe(player, place), place.pos().pos().toShortString(),
					place.danger().summary(), place.blocks().size(), place.animals().size(), place.chests(),
					// blocos suspeitos (evento 7): "não contados" = foto antiga, completada na próxima visita
					place.brushablesScannedAt() <= 0L ? "não contados" : place.brushables())), false);
		}
		dev.imstillhere.jnpc.ExpeditionPlaces.state(player).ifPresentOrElse(
				state -> source.sendSuccess(() -> Component.literal(String.format(java.util.Locale.ROOT,
						"  expedição em curso: linha %d, %s, destino %s, fase %s, %d min de trabalho feitos",
						state.line() + 1, (state.unknown() ? "terras desconhecidas: " : "")
								+ state.place().map(place -> place.id().toString()).orElse("sem lugar (catálogo vazio)"),
						state.destination().map(pos -> pos.pos().toShortString()).orElse("?"), state.phase(), state.worked() / 1200L)), false),
				() -> source.sendSuccess(() -> Component.literal("  nenhuma expedição em curso"), false));
		int catalog = dev.imstillhere.data.ExpeditionCatalog.get(source.getServer()).size();
		source.sendSuccess(() -> Component.literal("Catálogo do mundo (terras desconhecidas): " + catalog + " lugar(es)"), false);
		return 1;
	}

	/**
	 * Executa /ish list: mostra cada JNPC registrado, onde está e há quanto tempo existe.
	 *
	 * @param source quem digitou o comando (jogador OP ou console)
	 * @return quantidade de JNPCs (o Brigadier usa o número como "resultado" do comando)
	 */
	private static int list(CommandSourceStack source) {
		MinecraftServer server = source.getServer();
		Collection<JnpcRecord> records = JnpcSavedData.get(server).all();
		// Fase 5, etapa 5: a fila (limite balance.max_jnpcs cheio), na ordem.
		Collection<JnpcRecord> queued = JnpcSavedData.get(server).queued();
		if (!queued.isEmpty()) {
			String names = String.join(", ", queued.stream().map(JnpcRecord::name).toList());
			source.sendSuccess(() -> Component.literal("Fila de JNPCs (" + queued.size() + "): " + names), false);
		}
		if (records.isEmpty()) {
			source.sendSuccess(() -> Component.literal("Nenhum JNPC ativo."), false);
			return 0;
		}
		source.sendSuccess(() -> Component.literal("JNPCs ativos: " + records.size() + " de " + ImStillHereConfig.BALANCE_MAX_JNPCS.get()), false);
		long now = System.currentTimeMillis();
		for (JnpcRecord record : records) {
			ServerPlayer player = server.getPlayerList().getPlayer(record.uuid());
			long minutes = (now - record.createdAtMillis()) / 60_000L;
			String where = player instanceof JnpcPlayer jnpc
					? jnpc.blockPosition().toShortString() + " em " + jnpc.level().dimension().location()
							+ ", " + (jnpc.brain() != null ? jnpc.brain().describe() : "parado")
							+ ", bolsa " + ExpeditionBag.of(jnpc).items().size() + "/" + ImStillHereConfig.GATHER_BAG_SLOTS.get()
							// Fase 5, etapa 4: ritmo de trabalho (eficiência e cansaço) e horas de sessão.
							+ String.format(java.util.Locale.ROOT, ", ritmo %d%% (sessão %.1f h)",
									WorkPace.percentOfPlayer(jnpc, server.overworld().getGameTime()),
									WorkPace.sessionTicks(jnpc, server.overworld().getGameTime()) / 72000.0)
							// Etapa 5: quanto falta para ir embora de vez por inatividade (servidor ligado).
							+ inactivityText(WorkPace.ticksUntilInactivity(
									WorkPace.sessionTicks(jnpc, server.overworld().getGameTime())))
							+ (record.pendingReplants().isEmpty() ? "" : ", " + record.pendingReplants().size() + " replantio(s) 2x2 esperando mudas")
							+ (jnpc.brain() != null && jnpc.brain().huntWaitMinutes() > 0
									? String.format(java.util.Locale.ROOT, ", próxima caça em %.1f min", jnpc.brain().huntWaitMinutes()) : "")
					: record.isTraveling()
							// Fora do mundo de propósito: reaparece na base quando a viagem acabar.
							? travelText(record) + " (chega em " + Math.max(0L, (record.arrivalAtMillis() - now) / 1000L) + " s)"
					: record.isFar()
							// Fase 4: só dados, longe de todos os jogadores; volta quando alguém chegar perto.
							// Minutos pelo relógio do mundo (20 ticks por segundo, 1200 por minuto).
							? "longe, só dados, em " + record.farPos().orElseThrow().pos().toShortString() + " em "
									+ record.farPos().orElseThrow().dimension().location() + " há "
									+ Math.max(0L, (server.overworld().getGameTime() - record.farSince()) / 1200L) + " min"
									// Fim previsto pelo FarClock (fome ou bolsa cheia), em minutos de servidor ligado.
									+ (record.farEndsAt() > 0L
											? ", fim previsto em " + Math.max(0L, (record.farEndsAt() - server.overworld().getGameTime()) / 1200L) + " min"
											: ", sem fim previsto")
							// Ficha sem JNPC no mundo: não deveria acontecer; use /ish clear para limpar.
							: "registrado, mas fora do mundo";
			// Sem o UUID (pedido do usuário em 2026-12-07): o nome basta para os outros comandos.
			String line = "- " + record.name() + ": " + where + ", há " + minutes + " min";
			source.sendSuccess(() -> Component.literal(line), false);
		}
		return records.size();
	}

	/**
	 * Texto de uma viagem para o /ish list e o /ish debug allList.
	 *
	 * <p>Só a volta para casa guarda o ponto de partida na ficha (TravelInfo.from, para um jogador poder
	 * encontrar o JNPC no caminho). A ida da expedição e a viagem de depósito não guardam: nelas o texto
	 * mostra o destino, que a ficha guarda em farPos (onde o JNPC estará ao chegar), como faz o radar.
	 * Até 2026-12-12 todas diziam "viajando para casa", o que confundia na ida da expedição.
	 *
	 * @param record a ficha do JNPC que está viajando
	 * @return o texto, ex.: "viajando para casa" ou "viajando para 120, 64, -300 (minecraft:overworld)"
	 */
	private static String travelText(JnpcRecord record) {
		if (record.travel().from().isPresent()) {
			return "viajando para casa";
		}
		return record.farPos()
				.map(to -> "viajando para " + to.pos().toShortString() + " (" + to.dimension().location() + ")")
				.orElse("viajando");
	}

	/**
	 * Texto do /ish list para o tempo que falta até a saída por inatividade.
	 *
	 * @param ticks os ticks que faltam (Long.MAX_VALUE = regra desligada)
	 * @return o texto (vazio com a regra desligada)
	 */
	private static String inactivityText(long ticks) {
		if (ticks == Long.MAX_VALUE) {
			return "";
		}
		return String.format(java.util.Locale.ROOT, ", vai embora em %.1f h", ticks / 72000.0);
	}

	/**
	 * Executa /ish clear &lt;jogador&gt;: remove o JNPC pelo caminho seguro do JnpcManager
	 * (o estado vai para o arquivo do jogador, que o recebe no próximo login).
	 *
	 * @param context o contexto do comando (dá acesso a quem digitou e aos argumentos)
	 * @return 1 se removeu, 0 se não havia JNPC com esse nome
	 */
	private static int clear(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		String name = StringArgumentType.getString(context, PLAYER_ARGUMENT);
		Optional<JnpcRecord> record = JnpcSavedData.get(source.getServer()).findByName(name);
		if (record.isEmpty()) {
			source.sendFailure(Component.literal("Nenhum JNPC encontrado para " + name + "."));
			return 0;
		}
		Component reason = Component.literal("Removido por /ish clear");
		JnpcManager.remove(source.getServer(), record.get().uuid(), reason);
		// "true" no fim: avisa também os outros OPs, como fazem os comandos de administração do jogo.
		source.sendSuccess(() -> Component.literal("JNPC de " + record.get().name() + " removido; o estado volta ao jogador no próximo login."), true);
		return 1;
	}
}
