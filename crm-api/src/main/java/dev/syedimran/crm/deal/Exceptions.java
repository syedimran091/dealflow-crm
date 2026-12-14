package dev.syedimran.crm.deal;

final class Exceptions {
	private Exceptions() {
	}
}

class IllegalStageMoveException extends RuntimeException {
	IllegalStageMoveException(Stage from, Stage to) {
		super("Can't move a deal from " + from + " to " + to + ". Allowed: " + from.next());
	}
}

class DealNotFoundException extends RuntimeException {
	DealNotFoundException(long id) {
		super("Deal " + id + " not found");
	}
}

class StaleDealException extends RuntimeException {
	StaleDealException(long id, long expected, long actual) {
		super("Deal " + id + " was changed by someone else (expected version " + expected + ", now " + actual
				+ "). Reload and try again.");
	}
}

class NotOwnerException extends RuntimeException {
	NotOwnerException(long id) {
		super("Only the deal owner can move deal " + id);
	}
}
