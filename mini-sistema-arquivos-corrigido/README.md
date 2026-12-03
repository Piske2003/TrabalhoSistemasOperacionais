# Mini Sistema de Arquivos

Aplicação didática em Java e JavaFX que simula um sistema de arquivos em memória.
A árvore de diretórios permite organizar arquivos, enquanto o mapa do disco mostra
como cada operação ocupa ou libera blocos.

## Requisitos de software

- **JDK 17 ou superior**. O Maven deve usar esse JDK. Se necessário, configure
  `JAVA_HOME` para apontar para a pasta de instalação do JDK.
- **Apache Maven 3.8 ou superior**, com o comando `mvn` disponível no `PATH`.
- **Ambiente gráfico** para abrir a aplicação JavaFX. O arquivo `executar.bat` é
  específico do Windows.
- **Conexão com a internet na primeira execução**, caso as dependências ainda
  não estejam no cache do Maven. O Maven baixa o JavaFX automaticamente.

Confira a versão do Maven e o JDK que ele está usando com `mvn -version`.

## Como executar

Se baixou o projeto em ZIP, extraia os arquivos antes de executar.

**No Windows, pelo arquivo `executar.bat`.** Abra a pasta
`mini-sistema-arquivos-corrigido` e dê dois cliques em `executar.bat`. O script
chama o Maven para compilar o projeto e abrir a interface.

**Manualmente, pelo terminal.** A partir da raiz do repositório, execute

```sh
cd mini-sistema-arquivos-corrigido
mvn javafx:run
```

Se o terminal já estiver na pasta que contém o `pom.xml`, execute apenas
`mvn javafx:run`.

**Pela IDE.** No IntelliJ IDEA, importe a pasta como projeto Maven e execute
o objetivo `javafx:run` pelo painel Maven. No VS Code, abra a raiz do
repositório e selecione **Terminal > Run Task... > Executar Mini Sistema de
Arquivos (JavaFX)**.

## Cenários de alocação

Além da interface principal, o projeto tem uma janela com um cenário de
demonstração para cada estratégia de alocação. Cada cenário cria, exclui,
redimensiona e desfragmenta arquivos em um disco de 16 blocos, um passo por vez.

| Cenário | O que mostra |
|---|---|
| Contígua | Redução mantendo o início, crescimento no lugar, realocação quando o bloco seguinte está ocupado, fragmentação externa impedindo uma criação e a desfragmentação resolvendo o problema. |
| Indexada | Bloco de índice (`*` no mapa), dados espalhados pelo disco, aumento e redução sem realocar e desfragmentação sem mover nenhum bloco. |
| Encadeada | Cadeia de blocos pulando blocos ocupados, aumento e redução sem realocar e desfragmentação deixando cada cadeia em blocos consecutivos. |

**No Windows**, dê dois cliques em `cenarios.bat`. A janela abre no cenário
contíguo.

- Os botões **CONTÍGUA**, **INDEXADA** e **ENCADEADA**, no topo, trocam o cenário.
- **ANTERIOR**, **PRÓXIMO** e **REINICIAR** navegam pelos passos. As setas
  ← e → do teclado também funcionam, e os pontos no canto inferior esquerdo
  levam direto a um passo.
- Cada arquivo tem uma cor. Blocos de índice aparecem com borda tracejada e `*`.
  A borda amarela marca os blocos que mudaram em relação ao passo anterior.
- Abaixo do disco ficam os arquivos (tamanho, folga e blocos) e o que aconteceu
  no passo, como o resultado de um redimensionamento ou uma operação recusada.

**Manualmente**, na pasta que contém o `pom.xml`, execute
`mvn javafx:run@cenarios`. No VS Code, use
**Terminal > Run Task... > Executar cenários de alocação (janela)**.

**Versão de terminal.** Os mesmos cenários podem ser impressos no terminal com
`mvn -q compile exec:java` (abre um menu) ou
`mvn -q compile exec:java "-Dexec.args=todos"` (também aceita `contigua`,
`indexada` ou `encadeada`). Exemplo do mapa impresso (alocação indexada):

```
   Bloco  00  01  02  03  04  05  06  07  08  09  10  11  12  13  14  15
   Disco [B ][B ][D*][B*][B ][C*][C ][D ][D ][D ][D ][D ][  ][  ][  ][  ]
     B = b.bin   2100 B   índice 3 -> [4, 0, 1]              folga 972 B
     C = c.bin   1000 B   índice 5 -> [6]                    folga 24 B
     D = d.bin   5000 B   índice 2 -> [7, 8, 9, 10, 11]      folga 120 B
     Livres: 4/16   (* = bloco de índice)
```

## Como funciona

- Árvore virtual de diretórios e arquivos.
- Criação de pastas e arquivos com tamanho em bytes.
- Sugestão automática de nomes disponíveis na pasta, como `documento.txt` e
  `documento (1).txt`.
- Alteração do tamanho de arquivos com permissão de escrita (veja
  [Alteração de tamanho](#alteração-de-tamanho)).
- Disco virtual configurável pela tela (botão **Configurar Disco**): quantidade de blocos
  (1 a 100.000.000) e tamanho do bloco (1 B a 1 GiB, aceita `512`, `4 KB`, `1 MB`), com
  predefinições. O padrão é 64 blocos de 4 KiB. Reconfigurar apaga o conteúdo do disco.
- Suporte a grandes volumes: bitmap em `BitSet` com contador de blocos ocupados, blocos de
  cada arquivo em `int[]`, tamanhos em `long` (arquivos acima de 2 GiB) e mapa do disco
  desenhado em Canvas com rolagem, que desenha só os blocos visíveis.
- Tamanhos de arquivo aceitam unidades: `1500`, `64 KB`, `1,5 MB`, `3 GB`.
- Escolha da estratégia de alocação na tela inicial: encadeada, contígua ou indexada.
- Ao trocar a estratégia, o disco virtual é reiniciado, removendo pastas, arquivos e usuários.
- A desfragmentação não é exibida para a estratégia indexada, pois seus blocos não dependem de ordem contígua.
- Alocação contígua em sequência de blocos livres e alocação indexada com um bloco reservado para o índice.
- Exibição de caminho, tamanho e blocos alocados.
- Exclusão de arquivos/pastas, liberando recursivamente os blocos.
- Desfragmentação dos blocos ocupados (veja [Desfragmentação](#desfragmentação)).
- Contadores de blocos livres/ocupados, arquivos e diretórios.
- Testes unitários do serviço de sistema de arquivos.
- Usuários identificados somente por nome e permissões de leitura, escrita e execução por arquivo.
- Permissão de exclusão por arquivo; somente usuários com essa permissão podem apagar arquivos.
- Representação visual interativa do Slack Space (fragmentação interna) proporcional em cada bloco alocado.
- Mapeamento detalhado dos blocos de dados úteis versus espaço desperdiçado de folga no último bloco do arquivo.

## Alteração de tamanho

O espaço em disco é reservado em blocos inteiros. Se o novo tamanho do arquivo,
seja maior ou menor, couber na mesma quantidade de blocos que ele já ocupa, os
dados permanecem exatamente nos mesmos endereços físicos, em qualquer estratégia.

Quando a quantidade de blocos muda:

| Estratégia | Redução | Aumento |
|---|---|---|
| Contígua | Mantém o início e libera somente os blocos finais. | Cresce no lugar se os blocos logo após o fim estiverem livres; caso contrário, realoca o arquivo inteiro na primeira sequência livre suficiente. |
| Indexada | Mantém o bloco de índice e os primeiros blocos de dados e libera somente os finais. | Mantém os blocos atuais e acrescenta blocos livres em qualquer posição, já que o índice aponta para cada um. Nunca realoca. |
| Encadeada | Mantém os primeiros blocos da cadeia e libera somente os finais. | Mantém os blocos atuais e acrescenta blocos livres em qualquer posição ao fim da cadeia. Nunca realoca. |

Se não houver espaço suficiente, a operação é cancelada e o arquivo mantém o
tamanho e os blocos que tinha.

## Desfragmentação

- **Indexada:** os arquivos não são movidos, pois o bloco de índice localiza os
  dados em qualquer posição. Por isso o botão não aparece quando essa estratégia
  está selecionada.
- **Contígua:** cada arquivo, em ordem de posição no disco, vai para a primeira
  sequência livre que o comporte. Ele pode se aproximar do início do disco, mas
  nunca se afasta dele nem é dividido.
- **Encadeada:** os arquivos ocupam os blocos livres restantes a partir do início
  do disco e podem ficar intercalados com os blocos de arquivos indexados.

## Limitações didáticas
O conteúdo dos arquivos não é armazenado: o tamanho informado serve para calcular os blocos necessários. Os dados existem somente enquanto a aplicação está aberta. A estratégia de alocação é uma simulação simples de alocação por blocos, não uma implementação de um sistema operacional real.

## Testes
`mvn test`
