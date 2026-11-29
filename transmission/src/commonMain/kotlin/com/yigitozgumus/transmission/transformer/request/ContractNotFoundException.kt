package com.yigitozgumus.transmission.transformer.request

/**
 * Thrown to the caller of a query when no transformer, in this router or any globally registered router,
 * provides the requested contract.
 *
 * @property contractType kind of contract that was queried, such as `dataHolder` or `computation`
 * @property contractName the contract's debug name when it has one, otherwise its key
 */
class ContractNotFoundException internal constructor(
    val contractType: String,
    val contractName: String,
) : IllegalStateException("No $contractType found for contract $contractName")
