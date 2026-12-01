# Notas técnicas

- **Disco virtual:** vetor booleano representa o bitmap; `false` indica bloco livre e `true` indica ocupado.
- **Tamanho do bloco:** 1024 bytes.
- **Cálculo de blocos:** `ceil(tamanhoArquivo / tamanhoBloco)`; arquivos vazios não consomem bloco de dados. Na alocação indexada, um bloco adicional é reservado para o índice.
- **Diretórios:** árvore de nós; diretórios não consomem blocos neste modelo.
- **Exclusão:** percorre filhos, libera os blocos dos arquivos e remove o nó do diretório pai.
- **Alteração de tamanho:** se o novo tamanho ocupa a mesma quantidade de blocos, nenhum bloco muda. Na contígua, a redução mantém o início e o aumento cresce no lugar quando os blocos seguintes estão livres. Na indexada e na encadeada, os blocos atuais (e o índice) nunca mudam: a redução libera os blocos finais e o aumento acrescenta blocos livres de qualquer posição.
- **Desfragmentação:** arquivos indexados ficam no lugar. Os contíguos, em ordem de posição, vão para a primeira sequência livre que os comporte. Os encadeados preenchem os blocos livres restantes a partir do bloco zero. A quantidade de blocos de cada arquivo é preservada.
- **Cenários de demonstração:** `cenarios.Cenarios` define um roteiro por estratégia e executa cada passo no mesmo `VirtualFileSystem` da interface, guardando uma fotografia do disco ao fim de cada passo. `CenariosApp` exibe essas fotografias em uma janela JavaFX (`cenarios.bat`), e `CenariosAlocacao` as imprime no terminal.
- **Persistência:** não implementada; reiniciar a aplicação recria o disco vazio.
- **Usuários e permissões:** cada usuário possui somente um nome. Arquivos registram o proprietário e permissões independentes de leitura (`r`), escrita (`w`), execução (`x`) e exclusão (`d`) para cada usuário. Usuários novos não recebem permissões automaticamente nos arquivos existentes; a exclusão exige a permissão `d`.
