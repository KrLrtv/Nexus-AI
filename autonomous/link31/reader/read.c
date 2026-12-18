// ESP32 ROM UART download mode only. No flash writes, no persistent changes.
extern int esp_rom_spiflash_read(unsigned address, unsigned *dest, unsigned len);
extern int uart_tx_one_char(unsigned char c);
extern int uart_rx_one_char(unsigned char *c);
void read_image(void) {
    unsigned *buf=(unsigned *)0x3ffb0000u;
    unsigned char reply;
    for(unsigned n=0;n<2048;n++) {
        while(uart_rx_one_char(&reply)!=0) {}
        if(reply!=0x52 || esp_rom_spiflash_read(n*4096,buf,4096)!=0)break;
        uart_tx_one_char(0x4e);
        uart_tx_one_char(n&255);
        uart_tx_one_char(n>>8);
        for(unsigned j=0;j<4096;j++)uart_tx_one_char(((unsigned char*)buf)[j]);
    }
    for(;;) {}
}
