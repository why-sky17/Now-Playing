import com.whysky17.nowplaying.logic.TransferResume;

/** Run with java -ea after compiling alongside TransferResume. No game or audio device needed. */
public class TransferCheck {
	public static void main(String[] args) {
		var resume = new TransferResume();
		resume.join();
		assert resume.poll(1, false, true) == null; // initial login
		resume.leave("custom", 45678, true, 2);
		assert resume.poll(3, false, true) == null; // still on old server
		resume.join();
		assert resume.poll(4, false, false) == null; // loading screen
		resume.leave("menu", 0, false, 5); // second hop before first one settled
		assert resume.poll(6, false, true) == null;
		resume.join();
		assert new TransferResume.Track("custom", 45678, true).equals(resume.poll(7, false, true));
		assert !resume.pending() && resume.poll(8, false, true) == null;
		resume.leave("disc", 9012, false, 9);
		resume.join();
		assert new TransferResume.Track("disc", 9012, false).equals(resume.poll(10, false, true));
		resume.leave("custom", 25, false, 11);
		resume.join();
		assert resume.poll(12, true, true) == null && !resume.pending(); // real disconnect
		resume.leave("custom", 900, false, 13);
		resume.join();
		assert resume.poll(60_000_000_013L, false, true) == null && !resume.pending();
		resume.leave("custom", 300, true, 100);
		resume.cancel(); // explicit user action
		resume.join();
		assert resume.poll(101, false, true) == null;
		System.out.println("Transfer checks passed");
	}
}
