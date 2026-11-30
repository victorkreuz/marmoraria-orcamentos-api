package com.marmoraria.orcamentos.service;

import com.marmoraria.orcamentos.entity.ItemOrcamento;
import com.marmoraria.orcamentos.entity.Orcamento;
import com.marmoraria.orcamentos.entity.ProdutoServico;
import com.marmoraria.orcamentos.entity.UnidadeMedida;
import com.marmoraria.orcamentos.exception.ResourceNotFoundException;
import com.marmoraria.orcamentos.repository.ItemOrcamentoRepository;
import com.marmoraria.orcamentos.repository.OrcamentoRepository;
import com.marmoraria.orcamentos.repository.ProdutoServicoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class ItemOrcamentoService {
    @Autowired
    ItemOrcamentoRepository itemOrcamentoRepository;

    @Autowired
    OrcamentoRepository orcamentoRepository;

    @Autowired
    ProdutoServicoRepository produtoServicoRepository;

    @Transactional
    public ItemOrcamento salvar(ItemOrcamento itemOrcamento) {
        calcularValorTotal(itemOrcamento);
        ItemOrcamento itemSalvo = itemOrcamentoRepository.save(itemOrcamento);
        recalcularOrcamentoDoItem(itemSalvo);
        return itemSalvo;
    }

    public ItemOrcamento buscarPorId(Long id) {
        return itemOrcamentoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Item nao encontrado"));
    }

    public List<ItemOrcamento> buscarItemOrcamento() {
        return itemOrcamentoRepository.findAll();
    }

    @Transactional
    public ItemOrcamento editar(ItemOrcamento itemOrcamento) {
        ItemOrcamento itemExistente = buscarPorId(itemOrcamento.getId());
        if (itemOrcamento.getOrcamento() == null) {
            itemOrcamento.setOrcamento(itemExistente.getOrcamento());
        }
        calcularValorTotal(itemOrcamento);
        ItemOrcamento itemSalvo = itemOrcamentoRepository.save(itemOrcamento);
        recalcularOrcamentoDoItem(itemSalvo);
        return itemSalvo;
    }

    @Transactional
    public void excluir(Long id) {
        ItemOrcamento item = buscarPorId(id);
        Long orcamentoId = item.getOrcamento() == null ? null : item.getOrcamento().getId();
        itemOrcamentoRepository.deleteById(id);
        recalcularOrcamento(orcamentoId);
    }

    public void calcularValorTotal(ItemOrcamento itemOrcamento) {
        if (itemOrcamento.getQuantidade() == null) {
            throw new IllegalArgumentException("Quantidade é obrigatória");
        }

        BigDecimal precoUnitario = itemOrcamento.getPrecoUnitario();

        validarQuantidade(itemOrcamento);

        if (precoUnitario == null) {
            // Campo legado: precoUnitario e o campo atual, valorUnitario e mantido
            // como fallback para compatibilidade com dados/chamadores antigos.
            precoUnitario = itemOrcamento.getValorUnitario();
            if (precoUnitario == null) {
                throw new IllegalArgumentException("Preco unitario e obrigatorio");
            }
            itemOrcamento.setPrecoUnitario(precoUnitario);
        }

        if (itemOrcamento.getFreteIncluso() == null) {
            itemOrcamento.setFreteIncluso(true);
        } else if (Boolean.FALSE.equals(itemOrcamento.getFreteIncluso()) && itemOrcamento.getFreteValor() == null) {
            throw new IllegalArgumentException("Frete valor e obrigatorio quando o frete nao esta incluso");
        }

        BigDecimal valorDesconto = valorOuZero(itemOrcamento.getValorDesconto());
        BigDecimal quantidade = itemOrcamento.getQuantidade();
        BigDecimal subtotal = arredondar(precoUnitario.multiply(quantidade).subtract(valorDesconto));

        if (subtotal.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Valor total do item nao pode ser negativo");
        }
        itemOrcamento.setSubtotal(subtotal);
        itemOrcamento.setValorTotal(subtotal);
    }

    /**
     * The client sends the product as just {"id": N}, so the unit of measure is not
     * known until the product is loaded. Loading it here makes every path that
     * creates or updates an item apply the same rule.
     */
    private void validarQuantidade(ItemOrcamento itemOrcamento) {
        ProdutoServico produto = itemOrcamento.getProdutoServico();
        if (produto != null && produto.getId() != null) {
            produto = produtoServicoRepository.findById(produto.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Produto ou serviço não encontrado"));
            itemOrcamento.setProdutoServico(produto);
        }

        BigDecimal quantidade = itemOrcamento.getQuantidade();
        // stripTrailingZeros so that 1.500 and 2.00 are not seen as having extra decimals
        if (quantidade.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Quantidade aceita no máximo 2 casas decimais");
        }

        UnidadeMedida unidade = produto == null ? null : produto.getUnidadeMedida();
        boolean aceitaFracao = unidade == UnidadeMedida.M2 || unidade == UnidadeMedida.M3;
        if (!aceitaFracao && quantidade.stripTrailingZeros().scale() > 0) {
            throw new IllegalArgumentException("Quantidade deve ser um valor inteiro para itens em UN ou sem produto vinculado");
        }

        // Same scale as the column, so the subtotal is computed from exactly what is stored.
        itemOrcamento.setQuantidade(quantidade.setScale(2, RoundingMode.UNNECESSARY));
    }

    private BigDecimal arredondar(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }

    private void recalcularOrcamentoDoItem(ItemOrcamento itemOrcamento) {
        Long orcamentoId = itemOrcamento.getOrcamento() == null ? null : itemOrcamento.getOrcamento().getId();
        recalcularOrcamento(orcamentoId);
    }

    private void recalcularOrcamento(Long orcamentoId) {
        if (orcamentoId == null) {
            return;
        }

        Orcamento orcamento = orcamentoRepository.findById(orcamentoId)
                .orElseThrow(() -> new ResourceNotFoundException("Orcamento nao encontrado"));

        BigDecimal totalItens = itemOrcamentoRepository.findByOrcamentoId(orcamentoId).stream()
                .map(ItemOrcamento::getValorTotal)
                .map(this::valorOuZero)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal valorTotal = totalItens
                .add(valorOuZero(orcamento.getValorFrete()))
                .subtract(valorOuZero(orcamento.getValorDesconto()));

        if (valorTotal.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Valor total do orcamento nao pode ser negativo");
        }

        orcamento.setValorTotal(valorTotal);
        orcamentoRepository.save(orcamento);
    }

    private BigDecimal valorOuZero(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }
}
