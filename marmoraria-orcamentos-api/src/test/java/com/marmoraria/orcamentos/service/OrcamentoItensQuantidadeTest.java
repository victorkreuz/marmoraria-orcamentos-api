package com.marmoraria.orcamentos.service;

import com.marmoraria.orcamentos.entity.Cliente;
import com.marmoraria.orcamentos.entity.Financeiro;
import com.marmoraria.orcamentos.entity.ItemOrcamento;
import com.marmoraria.orcamentos.entity.Orcamento;
import com.marmoraria.orcamentos.entity.ProdutoServico;
import com.marmoraria.orcamentos.entity.StatusOrcamento;
import com.marmoraria.orcamentos.entity.UnidadeMedida;
import com.marmoraria.orcamentos.repository.ItemOrcamentoRepository;
import com.marmoraria.orcamentos.repository.MeioPagamentoRepository;
import com.marmoraria.orcamentos.repository.OrcamentoRepository;
import com.marmoraria.orcamentos.repository.ProdutoServicoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Wires the real OrcamentoService, ItemOrcamentoService and OrcamentoDocumentoService
 * (only the repositories are mocked) to check that every path applies the same quantity rules.
 */
@ExtendWith(MockitoExtension.class)
class OrcamentoItensQuantidadeTest {

    @Mock private OrcamentoRepository orcamentoRepository;
    @Mock private ItemOrcamentoRepository itemOrcamentoRepository;
    @Mock private MeioPagamentoRepository meioPagamentoRepository;
    @Mock private ProdutoServicoRepository produtoServicoRepository;

    private OrcamentoService orcamentoService;
    private OrcamentoDocumentoService documentoService;

    @BeforeEach
    void setUp() {
        ItemOrcamentoService itemService = new ItemOrcamentoService();
        itemService.itemOrcamentoRepository = itemOrcamentoRepository;
        itemService.orcamentoRepository = orcamentoRepository;
        itemService.produtoServicoRepository = produtoServicoRepository;

        orcamentoService = new OrcamentoService();
        orcamentoService.orcamentoRepository = orcamentoRepository;
        orcamentoService.itemOrcamentoRepository = itemOrcamentoRepository;
        orcamentoService.itemOrcamentoService = itemService;
        orcamentoService.meioPagamentoRepository = meioPagamentoRepository;

        documentoService = new OrcamentoDocumentoService();
        ReflectionTestUtils.setField(documentoService, "orcamentoService", orcamentoService);

        lenient().when(orcamentoRepository.save(any(Orcamento.class))).thenAnswer(i -> i.getArgument(0));
        lenient().when(itemOrcamentoRepository.findByOrcamentoId(any())).thenReturn(List.of());
    }

    private void produtoNoBanco(long id, UnidadeMedida unidade) {
        ProdutoServico p = new ProdutoServico();
        p.setId(id);
        p.setNome("Produto " + id);
        p.setUnidadeMedida(unidade);
        p.setValorUnitario(BigDecimal.TEN);
        when(produtoServicoRepository.findById(id)).thenReturn(Optional.of(p));
    }

    /** Product reference as the JSON payload delivers it: id only, no unit. */
    private ProdutoServico referencia(long id) {
        ProdutoServico p = new ProdutoServico();
        p.setId(id);
        return p;
    }

    private ItemOrcamento item(String nome, ProdutoServico produto, String qtd, String preco) {
        ItemOrcamento item = new ItemOrcamento();
        item.setNome(nome);
        item.setProdutoServico(produto);
        item.setQuantidade(new BigDecimal(qtd));
        item.setPrecoUnitario(new BigDecimal(preco));
        item.setFreteIncluso(true);
        return item;
    }

    private Orcamento orcamentoCom(ItemOrcamento... itens) {
        Orcamento o = new Orcamento();
        o.setCliente(new Cliente());
        o.getCliente().setNome("Cliente Teste");
        o.setDataEmissao(LocalDate.now());
        o.setStatusOrcamento(StatusOrcamento.SOLICITADO);
        o.setFinanceiro(new Financeiro());
        o.setItemOrcamentoList(List.of(itens));
        return o;
    }

    @Test
    void criarOrcamento_itemUnVinculadoComFracao_ehRejeitado() {
        produtoNoBanco(4L, UnidadeMedida.UN);
        Orcamento o = orcamentoCom(item("Cuba", referencia(4L), "0.98", "100.00"));

        assertThatThrownBy(() -> orcamentoService.salvar(o))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Quantidade deve ser um valor inteiro");
    }

    @Test
    void atualizarOrcamento_itemUnVinculadoComFracao_ehRejeitado() {
        produtoNoBanco(4L, UnidadeMedida.UN);
        Orcamento o = orcamentoCom(item("Cuba", referencia(4L), "0.98", "100.00"));
        o.setId(7L);
        when(orcamentoRepository.findById(7L)).thenReturn(Optional.of(o));

        assertThatThrownBy(() -> orcamentoService.editar(o))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Quantidade deve ser um valor inteiro");
    }

    @Test
    void criarOrcamento_itemM2Com1785_ehRejeitadoPorCasasDecimais() {
        produtoNoBanco(5L, UnidadeMedida.M2);
        Orcamento o = orcamentoCom(item("Quartzito", referencia(5L), "1.785", "1500.00"));

        assertThatThrownBy(() -> orcamentoService.salvar(o))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Quantidade aceita no máximo 2 casas decimais");
    }

    @Test
    void criarOrcamento_itemM2Com175_ehAceitoESubtotalUsaAQuantidade() {
        produtoNoBanco(5L, UnidadeMedida.M2);
        ItemOrcamento quartzito = item("Quartzito", referencia(5L), "1.75", "1500.00");
        Orcamento o = orcamentoCom(quartzito);

        orcamentoService.salvar(o);

        assertThat(quartzito.getSubtotal()).isEqualByComparingTo("2625.00");
        assertThat(o.getValorTotal()).isEqualByComparingTo("2625.00");
    }

    @Test
    void gerarHtml_orcamentoValidoComItemM2Fracionado_funciona() {
        produtoNoBanco(5L, UnidadeMedida.M2);
        Orcamento o = orcamentoCom(item("Quartzito", referencia(5L), "1.75", "1500.00"));
        o.setId(9L);
        o.setNumero("2026-0001");
        orcamentoService.salvar(o);
        when(orcamentoRepository.findById(9L)).thenReturn(Optional.of(o));

        String html = documentoService.gerarHtml(9L, null);

        assertThat(html).contains("Quartzito").contains("1,75");
    }
}
