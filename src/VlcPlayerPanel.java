import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery;
import uk.co.caprica.vlcj.player.component.EmbeddedMediaPlayerComponent;

import javax.swing.*;
import java.awt.*;

public class VlcPlayerPanel extends JPanel {

    private final EmbeddedMediaPlayerComponent mediaPlayerComponent;
    private JFrame fullscreenFrame;
    private EmbeddedMediaPlayerComponent fullscreenPlayer;
    private boolean isFullscreen = false;

    // 🧠 Bizim state'imiz
    private String currentMediaPath;
    private long totalSizeBytes;

    public VlcPlayerPanel() {
        // VLC native kütüphaneleri bul
        new NativeDiscovery().discover();

        setLayout(new BorderLayout());

        mediaPlayerComponent = new EmbeddedMediaPlayerComponent();
        add(mediaPlayerComponent, BorderLayout.CENTER);

        // Kontrol butonları
        JPanel controls = new JPanel(new FlowLayout());
        JButton playBtn = new JButton("Play");
        JButton pauseBtn = new JButton("Pause");
        JButton stopBtn = new JButton("Stop");
        JButton fullBtn = new JButton("Fullscreen");

        // Volume control
        JLabel volumeLabel = new JLabel("Volume:");
        JSlider volumeSlider = new JSlider(0, 100, 50);
        volumeSlider.setPreferredSize(new Dimension(150, 25));
        volumeSlider.setPaintTicks(true);
        volumeSlider.setMajorTickSpacing(25);
        volumeSlider.setPaintLabels(false);
        
        // Set initial volume
        mediaPlayerComponent.mediaPlayer().audio().setVolume(50);
        
        // Volume slider listener
        volumeSlider.addChangeListener(e -> {
            int volume = volumeSlider.getValue();
            mediaPlayerComponent.mediaPlayer().audio().setVolume(volume);
        });

        controls.add(playBtn);
        controls.add(pauseBtn);
        controls.add(stopBtn);
        controls.add(fullBtn);
        controls.add(volumeLabel);
        controls.add(volumeSlider);

        add(controls, BorderLayout.SOUTH);

        // Buton davranışları
        playBtn.addActionListener(e -> play());
        pauseBtn.addActionListener(e -> mediaPlayerComponent.mediaPlayer().controls().pause());
        stopBtn.addActionListener(e -> mediaPlayerComponent.mediaPlayer().controls().stop());

        // 🔥 FULLSCREEN - Create separate fullscreen window
        fullBtn.addActionListener(e -> toggleFullscreen());
    }

    // GuiApp burayı çağırıyor: dosya indirilmeye başlanırken
    public void prepareMedia(String path, long fileSize) {
        this.currentMediaPath = path;
        this.totalSizeBytes = fileSize;

        // medya yüklensin ama oynatma başlatılmasın
        if (currentMediaPath != null) {
            mediaPlayerComponent.mediaPlayer().media().prepare(currentMediaPath);
        }
    }

    // 🔥 Otomatik oynatma için GuiApp burayı çağıracak
    public void play() {
        if (currentMediaPath != null) {
            mediaPlayerComponent.mediaPlayer().controls().play();
        }
    }

    private void toggleFullscreen() {
        SwingUtilities.invokeLater(() -> {
            try {
                if (!isFullscreen) {
                    // Create a separate fullscreen popup window
                    GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
                    GraphicsDevice gd = ge.getDefaultScreenDevice();
                    
                    fullscreenFrame = new JFrame("Fullscreen Video");
                    fullscreenFrame.setUndecorated(true);
                    fullscreenFrame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
                    fullscreenFrame.setAlwaysOnTop(false);
                    fullscreenFrame.setBackground(Color.BLACK);
                    
                    // Create a new media player component for fullscreen
                    fullscreenPlayer = new EmbeddedMediaPlayerComponent();
                    
                    // Create control panel for fullscreen window
                    JPanel fullscreenControls = new JPanel(new FlowLayout(FlowLayout.CENTER, 20, 10));
                    fullscreenControls.setBackground(new Color(0, 0, 0, 200)); // Semi-transparent black
                    fullscreenControls.setOpaque(true);
                    
                    // Create play and pause buttons for fullscreen
                    JButton fullscreenPlayBtn = new JButton("▶ Play");
                    JButton fullscreenPauseBtn = new JButton("⏸ Pause");
                    
                    // Style the buttons for fullscreen
                    fullscreenPlayBtn.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
                    fullscreenPauseBtn.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
                    fullscreenPlayBtn.setPreferredSize(new Dimension(120, 40));
                    fullscreenPauseBtn.setPreferredSize(new Dimension(120, 40));
                    fullscreenPlayBtn.setBackground(new Color(50, 50, 50));
                    fullscreenPauseBtn.setBackground(new Color(50, 50, 50));
                    fullscreenPlayBtn.setForeground(Color.WHITE);
                    fullscreenPauseBtn.setForeground(Color.WHITE);
                    fullscreenPlayBtn.setFocusPainted(false);
                    fullscreenPauseBtn.setFocusPainted(false);
                    
                    // Add button actions
                    fullscreenPlayBtn.addActionListener(e -> {
                        if (fullscreenPlayer != null) {
                            fullscreenPlayer.mediaPlayer().controls().play();
                        }
                    });
                    
                    fullscreenPauseBtn.addActionListener(e -> {
                        if (fullscreenPlayer != null) {
                            fullscreenPlayer.mediaPlayer().controls().pause();
                        }
                    });
                    
                    fullscreenControls.add(fullscreenPlayBtn);
                    fullscreenControls.add(fullscreenPauseBtn);
                    
                    // Add components to fullscreen frame
                    fullscreenFrame.setLayout(new BorderLayout());
                    fullscreenFrame.add(fullscreenPlayer, BorderLayout.CENTER);
                    fullscreenFrame.add(fullscreenControls, BorderLayout.SOUTH);
                    
                    // Add escape key listener to exit fullscreen
                    fullscreenFrame.addKeyListener(new java.awt.event.KeyAdapter() {
                        @Override
                        public void keyPressed(java.awt.event.KeyEvent e) {
                            if (e.getKeyCode() == java.awt.event.KeyEvent.VK_ESCAPE || 
                                e.getKeyCode() == java.awt.event.KeyEvent.VK_F11) {
                                toggleFullscreen();
                            }
                        }
                    });
                    
                    // Also add window close listener
                    fullscreenFrame.addWindowListener(new java.awt.event.WindowAdapter() {
                        @Override
                        public void windowClosing(java.awt.event.WindowEvent e) {
                            toggleFullscreen();
                        }
                    });
                    
                    // Set fullscreen or maximize first
                    if (gd.isFullScreenSupported()) {
                        gd.setFullScreenWindow(fullscreenFrame);
                    } else {
                        // Fallback: maximize to screen size
                        Dimension screenSize = Toolkit.getDefaultToolkit().getScreenSize();
                        fullscreenFrame.setSize(screenSize);
                        fullscreenFrame.setLocationRelativeTo(null);
                    }
                    
                    // Make frame visible first - component must be displayable before playing
                    fullscreenFrame.setVisible(true);
                    fullscreenFrame.requestFocus();
                    
                    // Wait for component to be displayable, then play media
                    // Use a small delay to ensure the component is ready
                    new Thread(() -> {
                        try {
                            // Wait for component to be displayable
                            while (!fullscreenPlayer.isDisplayable()) {
                                Thread.sleep(50);
                            }
                            
                            // Additional small delay to ensure everything is ready
                            Thread.sleep(100);
                            
                            // Now play the media on EDT
                            SwingUtilities.invokeLater(() -> {
                                try {
                                    if (currentMediaPath != null && fullscreenFrame != null && fullscreenFrame.isVisible()) {
                                        // Get current playback position and state
                                        boolean wasPlaying = mediaPlayerComponent.mediaPlayer().status().isPlaying();
                                        long time = mediaPlayerComponent.mediaPlayer().status().time();
                                        
                                        // Pause main player
                                        if (wasPlaying) {
                                            mediaPlayerComponent.mediaPlayer().controls().pause();
                                        }
                                        
                                        // Play in fullscreen window from the same position
                                        fullscreenPlayer.mediaPlayer().media().play(currentMediaPath);
                                        fullscreenPlayer.mediaPlayer().controls().setTime(time);
                                        
                                        // Sync volume
                                        fullscreenPlayer.mediaPlayer().audio().setVolume(
                                            mediaPlayerComponent.mediaPlayer().audio().volume());
                                        
                                        // Resume playback if it was playing
                                        if (wasPlaying) {
                                            fullscreenPlayer.mediaPlayer().controls().play();
                                        }
                                    }
                                } catch (Exception ex) {
                                    System.err.println("Error playing in fullscreen: " + ex.getMessage());
                                    ex.printStackTrace();
                                }
                            });
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }).start();
                    
                    isFullscreen = true;
                } else {
                    // Exit fullscreen
                    GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
                    GraphicsDevice gd = ge.getDefaultScreenDevice();
                    
                    if (fullscreenFrame != null) {
                        // Get playback state from fullscreen player before closing
                        boolean wasPlaying = false;
                        long time = 0;
                        
                        if (fullscreenPlayer != null) {
                            try {
                                wasPlaying = fullscreenPlayer.mediaPlayer().status().isPlaying();
                                time = fullscreenPlayer.mediaPlayer().status().time();
                                
                                // Stop and release fullscreen player
                                fullscreenPlayer.mediaPlayer().controls().stop();
                                fullscreenPlayer.release();
                            } catch (Exception e) {
                                System.err.println("Error releasing fullscreen player: " + e.getMessage());
                            }
                            fullscreenPlayer = null;
                        }
                        
                        // Sync back to main player
                        if (currentMediaPath != null && time > 0) {
                            try {
                                mediaPlayerComponent.mediaPlayer().controls().setTime(time);
                                if (wasPlaying) {
                                    mediaPlayerComponent.mediaPlayer().controls().play();
                                }
                            } catch (Exception e) {
                                System.err.println("Error syncing playback: " + e.getMessage());
                            }
                        }
                        
                        if (gd.isFullScreenSupported()) {
                            gd.setFullScreenWindow(null);
                        }
                        fullscreenFrame.dispose();
                        fullscreenFrame = null;
                    }
                    
                    isFullscreen = false;
                }
            } catch (Exception e) {
                System.err.println("Fullscreen error: " + e.getMessage());
                e.printStackTrace();
                // Fallback: just use VLC's native fullscreen
                try {
                    if (!isFullscreen) {
                        mediaPlayerComponent.mediaPlayer().fullScreen().set(true);
                        isFullscreen = true;
                    } else {
                        mediaPlayerComponent.mediaPlayer().fullScreen().set(false);
                        isFullscreen = false;
                    }
                } catch (Exception ex) {
                    System.err.println("Fallback fullscreen error: " + ex.getMessage());
                }
            }
        });
    }
}
