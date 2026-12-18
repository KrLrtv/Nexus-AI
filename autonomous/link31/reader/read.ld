ENTRY(read_image)
SECTIONS {
 .text 0x40090000 : { *(.literal*) *(.text*) }
}
