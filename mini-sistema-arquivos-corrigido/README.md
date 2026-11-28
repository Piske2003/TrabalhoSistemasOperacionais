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

## Como funciona

- Árvore virtual de diretórios e arquivos.
- Criação de pastas e arquivos com tamanho em bytes.
- Sugestão automática de nomes disponíveis na pasta, como `documento.txt` e
  `documento (1).txt`.
- Alteração do tamanho de arquivos com permissão de escrita e realocação dos blocos.
- Disco virtual com 64 blocos de 1 KiB e bitmap de ocupação.
- Escolha da estratégia de alocação na tela inicial: encadeada, contígua ou indexada.
- Ao trocar a estratégia, o disco virtual é reiniciado, removendo pastas, arquivos e usuários.
- A desfragmentação não é exibida para a estratégia indexada, pois seus blocos não dependem de ordem contígua.
- Alocação contígua em sequência de blocos livres e alocação indexada com um bloco reservado para o índice.
- Exibição de caminho, tamanho e blocos alocados.
- Exclusão de arquivos/pastas, liberando recursivamente os blocos.
- Desfragmentação dos blocos ocupados, mantendo a ordem dos arquivos.
- Contadores de blocos livres/ocupados, arquivos e diretórios.
- Testes unitários do serviço de sistema de arquivos.
- Usuários identificados somente por nome e permissões de leitura, escrita e execução por arquivo.
- Permissão de exclusão por arquivo; somente usuários com essa permissão podem apagar arquivos.
- Representação visual interativa do Slack Space (fragmentação interna) proporcional em cada bloco alocado.
- Mapeamento detalhado dos blocos de dados úteis versus espaço desperdiçado de folga no último bloco do arquivo.

## Limitações didáticas
O conteúdo dos arquivos não é armazenado: o tamanho informado serve para calcular os blocos necessários. Os dados existem somente enquanto a aplicação está aberta. A estratégia de alocação é uma simulação simples de alocação por blocos, não uma implementação de um sistema operacional real.

## Testes
`mvn test`
