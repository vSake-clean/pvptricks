package pl.vsake.pvptricks;

/** Lista podpowiedzi czatu (CommandSuggestionsMixin) widziana z ekranu czatu. */
public interface CommandPopup {
	/** Enter: wybiera podpowiedź do komendy moda. @return false, gdy wiadomość ma się normalnie wysłać */
	boolean pvptricks$enter();
}
