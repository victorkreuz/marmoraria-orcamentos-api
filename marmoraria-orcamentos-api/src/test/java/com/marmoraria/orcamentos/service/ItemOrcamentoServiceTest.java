package com.marmoraria.orcamentos.service;

import com.marmoraria.orcamentos.entity.ItemOrcamento;
import com.marmoraria.orcamentos.entity.ProdutoServico;
import com.marmoraria.orcamentos.entity.UnidadeMedida;
import com.marmoraria.orcamentos.repository.ItemOrcamentoRepository;
import com.marmoraria.orcamentos.exception.ResourceNotFoundException;
import com.marmoraria.orcamentos.repository.OrcamentoRepository;
import com.marmoraria.orcamentos.repository.ProdutoServicoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ItemOrcamentoServiceTest {

    @Mock
    private ItemOrcamentoRepository itemOrcamentoRepository;

    @Mock
    private OrcamentoRepository orcamentoRepository;

    @Mock
    private ProdutoServicoRepository produtoServicoRepository;

    @InjectMocks
    private ItemOrcamentoService service;

    private ItemOrcamento item;

    @BeforeEach
    void setUp() {
        item = new ItemOrcamento();
        item.setQuantidade(BigDecimal.ONE);
        item.setPrecoUnitario(new BigDecimal("100.00"));
        item.setFreteIncluso(true);
    }

    @Test
    void calcularValorTotal_semDesconto_subtotalEhPrecoVezesQuantidade() {
        item.setQuantidade(new BigDecimal("3"));
        item.setPrecoUnitario(new BigDecimal("50.00"));

        service.calcularValorTotal(item);

        assertThat(item.getSubtotal()).isEqualByComparingTo("150.00");
        assertThat(item.getValorTotal()).isEqualByComparingTo("150.00");
    }

    @Test
    void calcularValorTotal_comDesconto_subtotalEhPrecoMenosDesconto() {
        item.setPrecoUnitario(new BigDecimal("200.00"));
        item.setValorDesconto(new BigDecimal("50.00"));

        service.calcularValorTotal(item);

        assertThat(item.getSubtotal()).isEqualByComparingTo("150.00");
    }

    @Test
    void calcularValorTotal_descontoMaiorQuePreco_lancaExcecao() {
        item.setPrecoUnitario(new BigDecimal("100.00"));
        item.setValorDesconto(new BigDecimal("150.00"));

        assertThatThrownBy(() -> service.calcularValorTotal(item))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nao pode ser negativo");
    }

    @Test
    void calcularValorTotal_freteNaoIncluso_semFreteValor_lancaExcecao() {
        item.setFreteIncluso(false);
        item.setFreteValor(null);

        assertThatThrownBy(() -> service.calcularValorTotal(item))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Frete valor e obrigatorio");
    }

    @Test
    void calcularValorTotal_freteNaoIncluso_comFreteValor_calculaNormalmente() {
        item.setFreteIncluso(false);
        item.setFreteValor(new BigDecimal("25.00"));

        service.calcularValorTotal(item);

        assertThat(item.getSubtotal()).isEqualByComparingTo("100.00");
    }

    @Test
    void calcularValorTotal_usaValorUnitarioComoFallback_quandoPrecoUnitarioNulo() {
        item.setPrecoUnitario(null);
        item.setValorUnitario(new BigDecimal("80.00"));

        service.calcularValorTotal(item);

        assertThat(item.getPrecoUnitario()).isEqualByComparingTo("80.00");
        assertThat(item.getSubtotal()).isEqualByComparingTo("80.00");
    }

    @Test
    void calcularValorTotal_precoUnitarioNuloEValorUnitarioNulo_lancaExcecao() {
        item.setPrecoUnitario(null);
        item.setValorUnitario(null);

        assertThatThrownBy(() -> service.calcularValorTotal(item))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Preco unitario e obrigatorio");
    }

    @Test
    void calcularValorTotal_freteNuloSetaIncluso() {
        item.setFreteIncluso(null);

        service.calcularValorTotal(item);

        assertThat(item.getFreteIncluso()).isTrue();
    }

    @Test
    void calcularValorTotal_arredondamentoHalfUp() {
        item.setPrecoUnitario(new BigDecimal("33.333"));
        item.setQuantidade(new BigDecimal("3"));

        service.calcularValorTotal(item);

        // 33.333 * 3 = 99.999 → rounds to 100.00 with HALF_UP
        assertThat(item.getSubtotal()).isEqualByComparingTo("100.00");
    }

    private ProdutoServico produtoEm(UnidadeMedida unidade) {
        ProdutoServico produto = new ProdutoServico();
        produto.setUnidadeMedida(unidade);
        return produto;
    }

    @Test
    void calcularValorTotal_produtoM2ComQuantidadeFracionada_calculaSubtotal() {
        item.setProdutoServico(produtoEm(UnidadeMedida.M2));
        item.setQuantidade(new BigDecimal("3.50"));
        item.setPrecoUnitario(new BigDecimal("100.00"));

        service.calcularValorTotal(item);

        assertThat(item.getSubtotal()).isEqualByComparingTo("350.00");
    }

    @Test
    void calcularValorTotal_produtoUnComQuantidadeInteira_calculaSubtotal() {
        item.setProdutoServico(produtoEm(UnidadeMedida.UN));
        item.setQuantidade(new BigDecimal("2"));
        item.setPrecoUnitario(new BigDecimal("40.00"));

        service.calcularValorTotal(item);

        assertThat(item.getSubtotal()).isEqualByComparingTo("80.00");
    }

    @Test
    void calcularValorTotal_produtoUnComQuantidadeFracionada_lancaExcecao() {
        item.setProdutoServico(produtoEm(UnidadeMedida.UN));
        item.setQuantidade(new BigDecimal("1.50"));

        assertThatThrownBy(() -> service.calcularValorTotal(item))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Quantidade deve ser um valor inteiro");
    }

    @Test
    void calcularValorTotal_itemSemProdutoComQuantidadeFracionada_lancaExcecao() {
        item.setProdutoServico(null);
        item.setQuantidade(new BigDecimal("1.50"));

        assertThatThrownBy(() -> service.calcularValorTotal(item))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Quantidade deve ser um valor inteiro");
    }

    @Test
    void calcularValorTotal_quantidadeNula_lancaExcecaoClaraEmVezDeNullPointer() {
        item.setQuantidade(null);

        assertThatThrownBy(() -> service.calcularValorTotal(item))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Quantidade é obrigatória");
    }

    /** Mimics what Jackson builds from {"produtoServico":{"id":N}}: only the id, no unit. */
    private ProdutoServico produtoSoComId(long id, UnidadeMedida unidadeNoBanco) {
        ProdutoServico referencia = new ProdutoServico();
        referencia.setId(id);
        ProdutoServico completo = produtoEm(unidadeNoBanco);
        completo.setId(id);
        when(produtoServicoRepository.findById(id)).thenReturn(Optional.of(completo));
        return referencia;
    }

    @Test
    void calcularValorTotal_produtoUnVinculadoSoPeloId_comFracao_lancaExcecao() {
        item.setProdutoServico(produtoSoComId(4L, UnidadeMedida.UN));
        item.setQuantidade(new BigDecimal("0.98"));

        assertThatThrownBy(() -> service.calcularValorTotal(item))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Quantidade deve ser um valor inteiro");
    }

    @Test
    void calcularValorTotal_produtoM2VinculadoSoPeloId_comFracaoValida_calculaSubtotal() {
        item.setProdutoServico(produtoSoComId(5L, UnidadeMedida.M2));
        item.setQuantidade(new BigDecimal("1.75"));
        item.setPrecoUnitario(new BigDecimal("1500.00"));

        service.calcularValorTotal(item);

        assertThat(item.getSubtotal()).isEqualByComparingTo("2625.00");
        assertThat(item.getProdutoServico().getUnidadeMedida()).isEqualTo(UnidadeMedida.M2);
    }

    @Test
    void calcularValorTotal_produtoM3_aceitaFracao() {
        item.setProdutoServico(produtoEm(UnidadeMedida.M3));
        item.setQuantidade(new BigDecimal("0.25"));
        item.setPrecoUnitario(new BigDecimal("400.00"));

        service.calcularValorTotal(item);

        assertThat(item.getSubtotal()).isEqualByComparingTo("100.00");
    }

    @Test
    void calcularValorTotal_tresCasasDecimais_lancaExcecao() {
        item.setProdutoServico(produtoEm(UnidadeMedida.M2));
        item.setQuantidade(new BigDecimal("1.785"));
        item.setPrecoUnitario(new BigDecimal("1500.00"));

        assertThatThrownBy(() -> service.calcularValorTotal(item))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Quantidade aceita no máximo 2 casas decimais");
    }

    @Test
    void calcularValorTotal_zerosAdicionaisNaoContamComoCasaDecimal_1500Aceito() {
        item.setProdutoServico(produtoEm(UnidadeMedida.M2));
        item.setQuantidade(new BigDecimal("1.500"));
        item.setPrecoUnitario(new BigDecimal("100.00"));

        service.calcularValorTotal(item);

        assertThat(item.getSubtotal()).isEqualByComparingTo("150.00");
    }

    @Test
    void calcularValorTotal_doisComDuasCasasZeradas_aceitoParaUn() {
        item.setProdutoServico(produtoEm(UnidadeMedida.UN));
        item.setQuantidade(new BigDecimal("2.00"));
        item.setPrecoUnitario(new BigDecimal("40.00"));

        service.calcularValorTotal(item);

        assertThat(item.getSubtotal()).isEqualByComparingTo("80.00");
    }

    @Test
    void calcularValorTotal_produtoInexistente_lancaNaoEncontrado() {
        ProdutoServico referencia = new ProdutoServico();
        referencia.setId(99L);
        item.setProdutoServico(referencia);
        when(produtoServicoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.calcularValorTotal(item))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Produto ou serviço não encontrado");
    }
}
