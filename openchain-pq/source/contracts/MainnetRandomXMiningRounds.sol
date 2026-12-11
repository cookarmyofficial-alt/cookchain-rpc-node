// SPDX-License-Identifier: Apache-2.0
pragma solidity ^0.8.26;

/// Mainnet COOK mining competition settled by ordinary QBFT transactions.
contract MainnetRandomXMiningRounds {
    uint256 public constant ROUND_BLOCKS = 32;
    uint256 public immutable target;
    uint256 public constant BUDGET = 70_000_000 ether;
    uint256 public constant INITIAL_REWARD = 0.5 ether;
    // Five Julian years per halving at 32 blocks per round and three seconds per block.
    uint256 public constant ROUNDS_PER_HALVING = 1_643_625;
    enum Tier { Bronze, Silver, Gold }
    uint256 public immutable firstRound;
    uint256 public totalPaid;
    bytes32 private constant DOMAIN = keccak256("Cookchain.RandomX.v1");
    struct Winner { address beneficiary; bytes32 score; bool claimed; }
    mapping(uint256 => Winner) public winners;
    mapping(uint256 => uint256) public winningBlock;
    uint256 public reserved;
    event Funded(address indexed sender, uint256 amount);
    event TierAwarded(uint256 indexed round, uint256 indexed workBlock, Tier tier, uint256 amount);
    event Leading(uint256 indexed round, address indexed beneficiary, bytes32 score);
    event Paid(uint256 indexed round, address indexed beneficiary, uint256 amount);

    constructor(uint256 workTarget) payable {
        require(block.chainid == 20261001 && workTarget > 0);
        require(msg.value >= INITIAL_REWARD && msg.value <= BUDGET);
        target = workTarget;
        firstRound = block.number / ROUND_BLOCKS;
        emit Funded(msg.sender, msg.value);
    }

    receive() external payable {
        require(totalPaid + address(this).balance <= BUDGET, "funding exceeds mining budget");
        emit Funded(msg.sender, msg.value);
    }

    function rewardForRound(uint256 round) public view returns (uint256) {
        if (round < firstRound) return 0;
        uint256 halvings = (round - firstRound) / ROUNDS_PER_HALVING;
        if (halvings > 2) halvings = 2;
        return INITIAL_REWARD >> halvings;
    }

    // Two hundred equal slots give one gold, twenty silver and 179 bronze.
    function tierForSlot(uint256 slot) public pure returns (Tier) {
        require(slot < 200, "invalid slot");
        if (slot == 0) return Tier.Gold;
        if (slot <= 20) return Tier.Silver;
        return Tier.Bronze;
    }

    function tierReward(uint256 round, Tier tier) public view returns (uint256) {
        uint256 base = rewardForRound(round);
        if (tier == Tier.Gold) return base * 10;
        if (tier == Tier.Silver) return base * 4;
        return base;
    }

    function reward() external view returns (uint256) {
        return rewardForRound(block.number / ROUND_BLOCKS);
    }

    function job(uint256 round, address beneficiary, bytes32 publicKeyHash, uint256 nonce)
        public view returns (bytes32)
    {
        require(round == block.number / ROUND_BLOCKS && round != 0, "round expired");
        return sha256(abi.encode(DOMAIN, block.chainid, address(this), round,
            blockhash(round * ROUND_BLOCKS - 1), beneficiary, publicKeyHash, nonce));
    }

    function submit(uint256 round, address beneficiary, uint256 nonce,
        bytes calldata key, bytes calldata signature) external
    {
        require(beneficiary != address(0) && key.length == 1952 && signature.length == 3309);
        bytes32 challenge = job(round, beneficiary, keccak256(key), nonce);
        (bool ok, bytes memory output) = address(0x0c02).staticcall(abi.encodePacked(challenge));
        require(ok && output.length == 32, "RandomX unavailable");
        bytes32 score = abi.decode(output, (bytes32));
        Winner storage winner = winners[round];
        require(uint256(score) < target && (winner.beneficiary == address(0) || score < winner.score), "insufficient work");
        (ok, output) = address(0x0c01).staticcall(abi.encodePacked(hex"434341310207a00ced", challenge, key, signature));
        require(ok && output.length == 32 && abi.decode(output, (uint256)) == 1, "invalid ML-DSA");
        if (winner.beneficiary == address(0)) {
            uint256 amount = tierReward(round, Tier.Gold);
            require(amount > 0 && totalPaid + reserved + amount <= BUDGET, "budget exhausted");
            require(address(this).balance - reserved >= amount, "treasury empty");
            reserved += amount;
        }
        winner.beneficiary = beneficiary;
        winner.score = score;
        winningBlock[round] = block.number;
        emit Leading(round, beneficiary, score);
    }

    function settle(uint256 round) external {
        Winner storage winner = winners[round];
        require(round < block.number / ROUND_BLOCKS && winner.beneficiary != address(0) && !winner.claimed);
        winner.claimed = true;
        uint256 drawBlock = (round + 1) * ROUND_BLOCKS;
        require(block.number > drawBlock, "draw block pending");
        bytes32 entropy = blockhash(drawBlock);
        Tier tier = Tier.Bronze;
        if (entropy != bytes32(0)) {
            uint256 draw = uint256(keccak256(abi.encode(block.chainid, address(this), round, winner.score, entropy)));
            tier = tierForSlot(draw % 200);
        }
        uint256 amount = tierReward(round, tier);
        reserved -= tierReward(round, Tier.Gold);
        emit TierAwarded(round, winningBlock[round], tier, amount);
        totalPaid += amount;
        (bool paid,) = payable(winner.beneficiary).call{value:amount}("");
        require(paid);
        emit Paid(round, winner.beneficiary, amount);
    }
}







